package com.smartlogix.order.client;

import java.math.BigDecimal;

public record InventoryAvailabilityResponse(
        String sku,
        int requestedQuantity,
        int availableQuantity,
        boolean available,
        BigDecimal price
) {}