package com.smartlogix.order.controller;

import com.smartlogix.order.dto.CreateOrderRequest;
import com.smartlogix.order.dto.OrderResponse;
import com.smartlogix.order.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private static final Set<String> PRIVILEGED_ROLES = Set.of(
            "ROLE_ADMIN",
            "ADMIN",
            "ROLE_WAREHOUSE_MANAGER",
            "WAREHOUSE_MANAGER"
    );

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public OrderResponse createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication
    ) {
        String authenticatedUsername = getAuthenticatedUsername(authentication);

        return orderService.createOrder(
                request,
                authenticatedUsername,
                canManageAllOrders(authentication)
        );
    }

    /*
     * ADMIN / BODEGUERO:
     * devuelve todos los pedidos.
     *
     * USUARIO NORMAL:
     * devuelve solamente sus propios pedidos.
     */
    @GetMapping
    public List<OrderResponse> listOrders(Authentication authentication) {
        String authenticatedUsername = getAuthenticatedUsername(authentication);

        return orderService.getOrdersForAuthenticatedUser(
                authenticatedUsername,
                canManageAllOrders(authentication)
        );
    }

    /*
     * Endpoint adicional por si más adelante el frontend
     * quiere llamar explícitamente a /api/orders/me.
     */
    @GetMapping("/me")
    public List<OrderResponse> listMyOrders(Authentication authentication) {
        String authenticatedUsername = getAuthenticatedUsername(authentication);

        return orderService.getOrdersForCustomer(
                authenticatedUsername
        );
    }

    /*
     * Un admin o bodeguero puede consultar cualquier pedido.
     * Un usuario normal solo puede consultar una orden cuyo
     * customerUsername sea igual a su username autenticado.
     */
    @GetMapping("/{orderNumber}")
    public OrderResponse findByOrderNumber(
            @PathVariable String orderNumber,
            Authentication authentication
    ) {
        String authenticatedUsername = getAuthenticatedUsername(authentication);

        return orderService.getOrderByNumberForAuthenticatedUser(
                orderNumber,
                authenticatedUsername,
                canManageAllOrders(authentication)
        );
    }

    @PutMapping("/{orderNumber}")
    public ResponseEntity<OrderResponse> updateOrder(
            @PathVariable String orderNumber,
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication
    ) {
        requireOrderManager(authentication);

        return ResponseEntity.ok(
                orderService.updateOrder(orderNumber, request)
        );
    }

    @DeleteMapping("/{orderNumber}")
    public ResponseEntity<Void> deleteOrder(
            @PathVariable String orderNumber,
            Authentication authentication
    ) {
        requireOrderManager(authentication);

        orderService.deleteOrder(orderNumber);

        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{orderNumber}/shipment")
    public OrderResponse updateShipmentInfo(
            @PathVariable String orderNumber,
            @RequestParam String trackingCode,
            @RequestParam String shipmentStatus,
            Authentication authentication
    ) {
        requireOrderManager(authentication);

        return orderService.updateShipmentInfo(
                orderNumber,
                trackingCode,
                shipmentStatus
        );
    }

    private boolean canManageAllOrders(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        return authentication.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(PRIVILEGED_ROLES::contains);
    }

    private void requireOrderManager(Authentication authentication) {
        if (!canManageAllOrders(authentication)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permisos para administrar pedidos."
            );
        }
    }

    private String getAuthenticatedUsername(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || "anonymousUser".equalsIgnoreCase(authentication.getName())) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Debes iniciar sesión para acceder a pedidos."
            );
        }

        return authentication.getName()
                .trim()
                .toLowerCase();
    }
}