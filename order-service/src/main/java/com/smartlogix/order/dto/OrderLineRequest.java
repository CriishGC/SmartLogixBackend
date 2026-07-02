package com.smartlogix.order.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record OrderLineRequest(
        @NotBlank(message = "El SKU no puede estar vacío") 
        String sku,
        
        @Min(value = 1, message = "La cantidad mínima es 1") 
        int quantity,
        
        @NotNull(message = "El precio unitario es obligatorio") 
        @DecimalMin(value = "0.0", message = "El precio no puede ser negativo") 
        BigDecimal unitPrice
) {}