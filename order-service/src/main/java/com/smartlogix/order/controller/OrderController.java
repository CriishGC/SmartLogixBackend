package com.smartlogix.order.controller;

import com.smartlogix.order.dto.CreateOrderRequest;
import com.smartlogix.order.dto.OrderResponse;
import com.smartlogix.order.service.OrderService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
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

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public OrderResponse createOrder(
            @Valid @RequestBody CreateOrderRequest request,
            Authentication authentication
    ) {
        return orderService.createOrder(
                request,
                authentication.getName()
        );
    }

    @GetMapping
    public List<OrderResponse> listOrders() {
        return orderService.getOrders();
    }

    @GetMapping("/{orderNumber}")
    public OrderResponse findByOrderNumber(
            @PathVariable String orderNumber
    ) {
        return orderService.getOrderByNumber(orderNumber);
    }

    @PutMapping("/{orderNumber}")
    public ResponseEntity<OrderResponse> updateOrder(
            @PathVariable String orderNumber,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        return ResponseEntity.ok(
                orderService.updateOrder(orderNumber, request)
        );
    }

    @DeleteMapping("/{orderNumber}")
    public ResponseEntity<Void> deleteOrder(
            @PathVariable String orderNumber
    ) {
        orderService.deleteOrder(orderNumber);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{orderNumber}/shipment")
    public OrderResponse updateShipmentInfo(
            @PathVariable String orderNumber,
            @RequestParam String trackingCode,
            @RequestParam String shipmentStatus
    ) {
        return orderService.updateShipmentInfo(
                orderNumber,
                trackingCode,
                shipmentStatus
        );
    }
}