package com.smartlogix.order.dto;

import com.smartlogix.order.domain.BenefitType;
import java.math.BigDecimal;

public record BenefitResponse(
        Long id,
        String name,
        String description,
        int requiredPoints,
        BenefitType type,
        BigDecimal discountValue,
        boolean active
) {
}