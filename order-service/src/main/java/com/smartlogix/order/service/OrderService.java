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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public OrderResponse createOrder(CreateOrderRequest request, String username) {
        PurchaseOrder order = buildOrder(request);

        /*
         * Este es el usuario al cual el administrador asigna la venta.
         * Será el dueño de los puntos y del beneficio seleccionado.
         */
        String customerAccount = normalizeUsername(request.customerUsername());

        order.setCustomerUsername(customerAccount);

        /*
         * Crea su cuenta de puntos si todavía no existe.
         */
        pointsService.getOrCreateAccount(customerAccount);

        /*
         * Guardamos primero para generar orderNumber mediante @PrePersist.
         * Lo necesitamos para asociar puntos, beneficio y envío.
         */
        repository.save(order);

        /*
         * Paso 1: revisar disponibilidad de todos los productos.
         */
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
        }

        /*
         * Paso 2: reservar inventario.
         */
        List<OrderLine> reservedLines = new ArrayList<>();

        for (OrderLine line : order.getLines()) {
            try {
                inventoryClient.reserve(line.getSku(), line.getQuantity());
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
         * Paso 3: buscar automáticamente si el cliente tiene
         * un beneficio SELECTED.
         *
         * Si tiene puntos suficientes:
         * - se aplica descuento;
         * - se descuentan puntos;
         * - se registra REDEEM;
         * - el beneficio pasa a APPLIED.
         *
         * Si no tiene un beneficio seleccionado, la venta sigue normal.
         */
        pointsService.applySelectedBenefitToOrder(
                customerAccount,
                order
        );

        /*
         * Paso 4: otorgar puntos según el total final.
         *
         * Si hubo descuento, los puntos se calculan sobre el monto
         * realmente pagado por el cliente.
         */
        int earnedPoints = pointsService.addPointsForOrder(
                customerAccount,
                order.getOrderNumber(),
                order.getTotalAmount()
        );

        order.setPointsEarned(earnedPoints);

        /*
         * Paso 5: solicitar envío.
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

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrders() {
        return repository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderByNumber(String orderNumber) {
        PurchaseOrder order = repository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new OrderNotFoundException(
                        "No existe la orden " + orderNumber
                ));

        return toResponse(order);
    }

    public OrderResponse updateOrder(
            String orderNumber,
            CreateOrderRequest request
    ) {
        PurchaseOrder order = repository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new OrderNotFoundException(
                        "No existe pedido: " + orderNumber
                ));

        /*
         * Por ahora bloqueamos cambios en ventas que ya generaron
         * o usaron puntos. Así evitamos desordenar el saldo del cliente.
         *
         * Más adelante se podrá implementar recálculo y reversa de puntos.
         */
        if (order.getPointsEarned() > 0 || order.getPointsRedeemed() > 0) {
            throw new IllegalStateException(
                    "No se puede modificar una venta que ya generó "
                            + "o utilizó puntos."
            );
        }

        order.setCustomerName(request.customerName().trim());
        order.setCustomerEmail(
                request.customerEmail().trim().toLowerCase()
        );
        order.setShippingAddress(request.shippingAddress().trim());

        BigDecimal subtotal = calculateSubtotal(request.lines());
        BigDecimal shippingCost = safeAmount(request.shippingCost());

        order.setSubtotalAmount(subtotal);
        order.setShippingCost(shippingCost);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setTotalAmount(subtotal.add(shippingCost));

        order.getLines().clear();

        for (OrderLineRequest lineRequest : request.lines()) {
            OrderLine line = new OrderLine();

            line.setSku(lineRequest.sku().trim().toUpperCase());
            line.setQuantity(lineRequest.quantity());
            line.setUnitPrice(lineRequest.unitPrice());

            order.addLine(line);
        }

        return toResponse(repository.save(order));
    }

    public OrderResponse updateShipmentInfo(
            String orderNumber,
            String trackingCode,
            String shipmentStatus
    ) {
        PurchaseOrder order = repository.findByOrderNumber(
                        orderNumber.trim().toUpperCase()
                )
                .orElseThrow(() -> new OrderNotFoundException(
                        "No existe pedido: " + orderNumber
                ));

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
        PurchaseOrder order = repository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new OrderNotFoundException(
                        "No existe pedido: " + orderNumber
                ));

        /*
         * Evita borrar ventas con movimientos de puntos,
         * porque aún no implementamos devolución automática.
         */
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

        BigDecimal subtotal = calculateSubtotal(request.lines());
        BigDecimal shippingCost = safeAmount(request.shippingCost());

        order.setCustomerName(request.customerName().trim());
        order.setCustomerEmail(
                request.customerEmail().trim().toLowerCase()
        );
        order.setShippingAddress(request.shippingAddress().trim());
        order.setStatus(OrderStatus.PENDING);

        /*
         * Al crear la venta todavía no sabemos si habrá descuento.
         * Por eso se inicia en cero.
         */
        order.setSubtotalAmount(subtotal);
        order.setShippingCost(shippingCost);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setTotalAmount(subtotal.add(shippingCost));

        for (OrderLineRequest lineRequest : request.lines()) {
            OrderLine line = new OrderLine();

            line.setSku(lineRequest.sku().trim().toUpperCase());
            line.setQuantity(lineRequest.quantity());
            line.setUnitPrice(lineRequest.unitPrice());

            order.addLine(line);
        }

        return order;
    }

    private BigDecimal calculateSubtotal(List<OrderLineRequest> lines) {
        return lines.stream()
                .map(line -> line.unitPrice()
                        .multiply(BigDecimal.valueOf(line.quantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal safeAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }

        return amount;
    }

    private String normalizeUsername(String rawUsername) {
        if (rawUsername == null || rawUsername.isBlank()) {
            throw new IllegalArgumentException(
                    "El usuario asignado a la venta es obligatorio"
            );
        }

        return rawUsername.trim().toLowerCase();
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
                // La orden queda rechazada; revisión operativa pendiente.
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