package com.smartlogix.inventory.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CreateInventoryItemRequest(
        @NotBlank String sku,
        @NotBlank String productName,
        @NotBlank String warehouseCode,
        @Min(0) int initialQuantity,
        @Min(0) int reorderLevel,
        @NotNull(message = "El precio es obligatorio") 
        @DecimalMin(value = "0.0", message = "El precio no puede ser negativo") 
        BigDecimal price
) {}