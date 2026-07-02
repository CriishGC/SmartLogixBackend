package com.smartlogix.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.math.BigDecimal;
import java.util.List;

public record CreateOrderRequest(
        @NotBlank String customerUsername,
        @NotBlank String customerName,
        @NotBlank @Email String customerEmail,
        @NotBlank String shippingAddress,

        /*
         * Costo normal del despacho.
         * Si el frontend todavía no lo envía, queda automáticamente en cero
         * para no romper las ventas actuales.
         */
        @DecimalMin(
                value = "0.00",
                inclusive = true,
                message = "El costo de envío no puede ser negativo"
        )
        BigDecimal shippingCost,

        @NotEmpty List<@Valid OrderLineRequest> lines
) {
    public CreateOrderRequest {
        if (shippingCost == null) {
            shippingCost = BigDecimal.ZERO;
        }
    }
}