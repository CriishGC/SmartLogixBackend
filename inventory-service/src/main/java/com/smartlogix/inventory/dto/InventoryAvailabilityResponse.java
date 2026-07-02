package com.smartlogix.inventory.dto;

import java.math.BigDecimal;

public record InventoryAvailabilityResponse(
        String sku,
        int requestedQuantity,
        int availableQuantity,
        boolean available,
        BigDecimal price
) {}