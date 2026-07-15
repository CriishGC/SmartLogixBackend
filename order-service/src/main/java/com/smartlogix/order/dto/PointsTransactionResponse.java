package com.smartlogix.order.dto;

import java.time.OffsetDateTime;

public record PointsTransactionResponse(
        String type,
        int points,
        String description,
        String orderNumber,
        OffsetDateTime createdAt
) {
}