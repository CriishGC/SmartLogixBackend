package com.smartlogix.order.dto;

import java.util.List;

public record PointsSummaryResponse(
        String username,
        int pointsBalance,
        List<PointsTransactionResponse> transactions
) {
}