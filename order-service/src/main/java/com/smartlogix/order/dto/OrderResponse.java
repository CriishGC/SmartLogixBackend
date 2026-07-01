package com.smartlogix.order.dto;

import com.smartlogix.order.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record OrderResponse(
        String orderNumber,
        OrderStatus status,

        // Datos del cliente asignado a la venta.
        String customerUsername,
        String customerName,
        String customerEmail,

        // Resumen económico de la venta.
        BigDecimal subtotalAmount,
        BigDecimal shippingCost,
        BigDecimal discountAmount,
        BigDecimal totalAmount,

        // Beneficio aplicado automáticamente, si corresponde.
        Long appliedBenefitId,
        String appliedBenefitName,
        int pointsRedeemed,
        int pointsEarned,

        // Datos logísticos.
        String trackingCode,
        String reason,
        String shippingAddress,

        // Fecha y productos de la venta.
        OffsetDateTime createdAt,
        List<OrderLineResponse> lines
) {
}