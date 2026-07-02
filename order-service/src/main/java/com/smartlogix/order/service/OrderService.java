package com.smartlogix.order.service;

import com.smartlogix.order.client.InventoryAvailabilityResponse;
import com.smartlogix.order.client.InventoryClient;
import com.smartlogix.order.client.InventoryClientException;
import com.smartlogix.order.client.ShipmentClient;
import com.smartlogix.order.client.ShipmentRequest;
import com.smartlogix.order.client.ShipmentResponse;
import com.smartlogix.order.domain.OrderLine;
import com.smartlogix.order.domain.OrderStatus;
import com.smartlogix.order.domain.PurchaseOrder;
import com.smartlogix.order.dto.CreateOrderRequest;
import com.smartlogix.order.dto.OrderLineRequest;
import com.smartlogix.order.dto.OrderLineResponse;
import com.smartlogix.order.dto.OrderResponse;
import com.smartlogix.order.exception.OrderNotFoundException;
import com.smartlogix.order.repository.PurchaseOrderRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class OrderService {

    private final PurchaseOrderRepository repository;
    private final InventoryClient inventoryClient;
    private final ShipmentClient shipmentClient;
    private final PointsService pointsService;

    public OrderService(
            PurchaseOrderRepository repository,
            InventoryClient inventoryClient,
            ShipmentClient shipmentClient,
            PointsService pointsService
    ) {
        this.repository = repository;
        this.inventoryClient = inventoryClient;
        this.shipmentClient = shipmentClient;
        this.pointsService = pointsService;
    }

    /*
     * Se conserva para no romper otra clase que todavía
     * pueda llamar este método con dos argumentos.
     */
    public OrderResponse createOrder(
            CreateOrderRequest request,
            String username
    ) {
        return createOrder(request, username, false);
    }

    /*
     * ADMIN / BODEGUERO:
     * pueden asignar una venta al customerUsername indicado
     * en el formulario.
     *
     * USUARIO NORMAL:
     * solo puede crear pedidos a su propio nombre.
     */
    public OrderResponse createOrder(
            CreateOrderRequest request,
            String authenticatedUsername,
            boolean canManageAllOrders
    ) {
        String authenticatedAccount = normalizeUsername(authenticatedUsername);
        String requestedCustomerAccount = normalizeUsername(
                request.customerUsername()
        );

        if (!canManageAllOrders
                && !authenticatedAccount.equalsIgnoreCase(
                        requestedCustomerAccount
                )) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No puedes crear pedidos asignados a otro usuario."
            );
        }

        String customerAccount = canManageAllOrders
                ? requestedCustomerAccount
                : authenticatedAccount;

        PurchaseOrder order = buildOrder(request);

        /*
         * Este es el campo que relaciona el pedido
         * con el usuario dueño.
         */
        order.setCustomerUsername(customerAccount);

        pointsService.getOrCreateAccount(customerAccount);

        /*
         * Paso 1:
         * Revisar disponibilidad y obtener el precio
         * oficial desde inventory-service.
         */
        BigDecimal realSubtotal = BigDecimal.ZERO;

        for (OrderLine line : order.getLines()) {
            InventoryAvailabilityResponse availability =
                    inventoryClient.checkAvailability(
                            line.getSku(),
                            line.getQuantity()
                    );

            if (availability == null || !availability.available()) {
                order.setStatus(OrderStatus.REJECTED);

                order.setRejectionReason(
                        "Inventario no disponible para el producto "
                                + line.getSku()
                );

                repository.save(order);

                return toResponse(order);
            }

            line.setUnitPrice(availability.price());

            BigDecimal lineTotal = availability.price()
                    .multiply(BigDecimal.valueOf(line.getQuantity()));

            realSubtotal = realSubtotal.add(lineTotal);
        }

        order.setSubtotalAmount(realSubtotal);
        order.setTotalAmount(
                realSubtotal.add(order.getShippingCost())
        );

        /*
         * Se guarda antes de reservar para generar
         * orderNumber mediante @PrePersist.
         */
        repository.save(order);

        /*
         * Paso 2:
         * Reservar inventario.
         */
        List<OrderLine> reservedLines = new ArrayList<>();

        for (OrderLine line : order.getLines()) {
            try {
                inventoryClient.reserve(
                        line.getSku(),
                        line.getQuantity()
                );

                reservedLines.add(line);

            } catch (InventoryClientException ex) {
                releaseReservedLines(reservedLines);

                order.setStatus(OrderStatus.REJECTED);

                order.setRejectionReason(
                        "No fue posible reservar inventario. "
                                + ex.getMessage()
                );

                repository.save(order);

                return toResponse(order);
            }
        }

        order.setStatus(OrderStatus.APPROVED);

        /*
         * Paso 3:
         * Aplicar beneficio pendiente del usuario dueño.
         */
        pointsService.applySelectedBenefitToOrder(
                customerAccount,
                order
        );

        /*
         * Paso 4:
         * Acumular puntos a la cuenta del usuario dueño.
         */
        int earnedPoints = pointsService.addPointsForOrder(
                customerAccount,
                order.getOrderNumber(),
                order.getTotalAmount()
        );

        order.setPointsEarned(earnedPoints);

        /*
         * Paso 5:
         * Solicitar el envío.
         */
        ShipmentResponse shipmentResponse = shipmentClient.requestShipment(
                new ShipmentRequest(
                        order.getOrderNumber(),
                        order.getShippingAddress(),
                        totalUnits(order)
                )
        );

        if (shipmentResponse == null
                || shipmentResponse.trackingCode() == null) {

            order.setStatus(OrderStatus.SHIPMENT_REQUESTED);

            order.setRejectionReason(
                    "Envío pendiente. Asignación manual requerida."
            );

            repository.save(order);

            return toResponse(order);
        }

        order.setStatus(OrderStatus.SHIPMENT_REQUESTED);

        order.setTrackingCode(
                shipmentResponse.trackingCode()
        );

        repository.save(order);

        return toResponse(order);
    }

    /*
     * Solo debe usarse desde funcionalidades administrativas.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrders() {
        return repository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /*
     * ADMIN / BODEGUERO:
     * reciben todos los pedidos.
     *
     * USUARIO NORMAL:
     * recibe únicamente sus propios pedidos.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersForAuthenticatedUser(
            String authenticatedUsername,
            boolean canManageAllOrders
    ) {
        if (canManageAllOrders) {
            return getOrders();
        }

        return getOrdersForCustomer(authenticatedUsername);
    }

    /*
     * Busca únicamente pedidos asociados a customerUsername.
     */
    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersForCustomer(
            String customerUsername
    ) {
        String normalizedUsername = normalizeUsername(customerUsername);

        return repository
                .findByCustomerUsernameIgnoreCaseOrderByCreatedAtDesc(
                        normalizedUsername
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /*
     * Conservado por compatibilidad interna.
     * Para consultas desde controller se usa el método protegido
     * getOrderByNumberForAuthenticatedUser.
     */
    @Transactional(readOnly = true)
    public OrderResponse getOrderByNumber(String orderNumber) {
        return toResponse(findOrderByNumber(orderNumber));
    }

    /*
     * Impide que un usuario normal consulte una orden ajena
     * escribiendo manualmente el número de orden.
     */
    @Transactional(readOnly = true)
    public OrderResponse getOrderByNumberForAuthenticatedUser(
            String orderNumber,
            String authenticatedUsername,
            boolean canManageAllOrders
    ) {
        PurchaseOrder order = findOrderByNumber(orderNumber);

        if (!canManageAllOrders) {
            String normalizedUsername = normalizeUsername(
                    authenticatedUsername
            );

            String orderOwner = order.getCustomerUsername();

            if (orderOwner == null
                    || !orderOwner.equalsIgnoreCase(normalizedUsername)) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "No tienes permisos para consultar este pedido."
                );
            }
        }

        return toResponse(order);
    }

    public OrderResponse updateOrder(
            String orderNumber,
            CreateOrderRequest request
    ) {
        PurchaseOrder order = findOrderByNumber(orderNumber);

        if (order.getPointsEarned() > 0 || order.getPointsRedeemed() > 0) {
            throw new IllegalStateException(
                    "No se puede modificar una venta que ya generó "
                            + "o utilizó puntos."
            );
        }

        /*
         * No se modifica customerUsername.
         * El pedido mantiene siempre a su dueño original.
         */
        order.setCustomerName(request.customerName().trim());

        order.setCustomerEmail(
                request.customerEmail().trim().toLowerCase()
        );

        order.setShippingAddress(
                request.shippingAddress().trim()
        );

        BigDecimal shippingCost = safeAmount(
                request.shippingCost()
        );

        order.setShippingCost(shippingCost);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.getLines().clear();

        BigDecimal realSubtotal = BigDecimal.ZERO;

        for (OrderLineRequest lineRequest : request.lines()) {
            OrderLine line = new OrderLine();

            line.setSku(
                    lineRequest.sku().trim().toUpperCase()
            );

            line.setQuantity(lineRequest.quantity());

            InventoryAvailabilityResponse availability =
                    inventoryClient.checkAvailability(
                            line.getSku(),
                            line.getQuantity()
                    );

            if (availability != null && availability.price() != null) {
                line.setUnitPrice(availability.price());
            } else {
                line.setUnitPrice(BigDecimal.ZERO);
            }

            realSubtotal = realSubtotal.add(
                    line.getUnitPrice()
                            .multiply(
                                    BigDecimal.valueOf(
                                            line.getQuantity()
                                    )
                            )
            );

            order.addLine(line);
        }

        order.setSubtotalAmount(realSubtotal);

        order.setTotalAmount(
                realSubtotal.add(shippingCost)
        );

        return toResponse(repository.save(order));
    }

    public OrderResponse updateShipmentInfo(
            String orderNumber,
            String trackingCode,
            String shipmentStatus
    ) {
        PurchaseOrder order = findOrderByNumber(orderNumber);

        if (trackingCode != null && !trackingCode.isBlank()) {
            order.setTrackingCode(
                    trackingCode.trim().toUpperCase()
            );
        }

        order.setRejectionReason(null);

        if ("DELIVERED".equals(shipmentStatus)) {
            order.setStatus(OrderStatus.APPROVED);
        } else {
            order.setStatus(OrderStatus.SHIPMENT_REQUESTED);
        }

        return toResponse(repository.save(order));
    }

    public void deleteOrder(String orderNumber) {
        PurchaseOrder order = findOrderByNumber(orderNumber);

        if (order.getPointsEarned() > 0 || order.getPointsRedeemed() > 0) {
            throw new IllegalStateException(
                    "No se puede eliminar una venta que ya generó "
                            + "o utilizó puntos."
            );
        }

        repository.delete(order);
    }

    private PurchaseOrder buildOrder(CreateOrderRequest request) {
        PurchaseOrder order = new PurchaseOrder();

        BigDecimal shippingCost = safeAmount(
                request.shippingCost()
        );

        order.setCustomerName(
                request.customerName().trim()
        );

        order.setCustomerEmail(
                request.customerEmail().trim().toLowerCase()
        );

        order.setShippingAddress(
                request.shippingAddress().trim()
        );

        order.setStatus(OrderStatus.PENDING);

        /*
         * Los valores definitivos se calculan usando
         * los precios oficiales de inventory-service.
         */
        order.setSubtotalAmount(BigDecimal.ZERO);
        order.setShippingCost(shippingCost);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setTotalAmount(shippingCost);

        for (OrderLineRequest lineRequest : request.lines()) {
            OrderLine line = new OrderLine();

            line.setSku(
                    lineRequest.sku().trim().toUpperCase()
            );

            line.setQuantity(lineRequest.quantity());

            /*
             * No se confía en el precio enviado por frontend.
             */
            line.setUnitPrice(BigDecimal.ZERO);

            order.addLine(line);
        }

        return order;
    }

    private PurchaseOrder findOrderByNumber(String orderNumber) {
        String normalizedOrderNumber = normalizeOrderNumber(orderNumber);

        return repository.findByOrderNumber(normalizedOrderNumber)
                .orElseThrow(() -> new OrderNotFoundException(
                        "No existe pedido: " + normalizedOrderNumber
                ));
    }

    private BigDecimal safeAmount(BigDecimal amount) {
        if (amount == null
                || amount.compareTo(BigDecimal.ZERO) < 0) {

            return BigDecimal.ZERO;
        }

        return amount;
    }

    private String normalizeUsername(String rawUsername) {
        if (rawUsername == null || rawUsername.isBlank()) {
            throw new IllegalArgumentException(
                    "El usuario asignado a la venta es obligatorio."
            );
        }

        return rawUsername.trim().toLowerCase();
    }

    private String normalizeOrderNumber(String orderNumber) {
        if (orderNumber == null || orderNumber.isBlank()) {
            throw new IllegalArgumentException(
                    "El número de pedido es obligatorio."
            );
        }

        return orderNumber.trim().toUpperCase();
    }

    private int totalUnits(PurchaseOrder order) {
        return order.getLines()
                .stream()
                .mapToInt(OrderLine::getQuantity)
                .sum();
    }

    private void releaseReservedLines(List<OrderLine> reservedLines) {
        for (OrderLine line : reservedLines) {
            try {
                inventoryClient.release(
                        line.getSku(),
                        line.getQuantity()
                );
            } catch (Exception ignored) {
                /*
                 * La orden queda rechazada y debe revisarse
                 * de forma operativa.
                 */
            }
        }
    }

    private OrderResponse toResponse(PurchaseOrder order) {
        List<OrderLineResponse> lines = order.getLines()
                .stream()
                .map(line -> new OrderLineResponse(
                        line.getSku(),
                        line.getQuantity(),
                        line.getUnitPrice(),
                        line.getUnitPrice()
                                .multiply(
                                        BigDecimal.valueOf(
                                                line.getQuantity()
                                        )
                                )
                ))
                .toList();

        return new OrderResponse(
                order.getOrderNumber(),
                order.getStatus(),

                order.getCustomerUsername(),
                order.getCustomerName(),
                order.getCustomerEmail(),

                order.getSubtotalAmount(),
                order.getShippingCost(),
                order.getDiscountAmount(),
                order.getTotalAmount(),

                order.getAppliedBenefitId(),
                order.getAppliedBenefitName(),
                order.getPointsRedeemed(),
                order.getPointsEarned(),

                order.getTrackingCode(),
                order.getRejectionReason(),
                order.getShippingAddress(),

                order.getCreatedAt(),
                lines
        );
    }
}