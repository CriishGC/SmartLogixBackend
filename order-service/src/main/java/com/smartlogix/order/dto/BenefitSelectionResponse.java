package com.smartlogix.order.dto;

import com.smartlogix.order.domain.BenefitSelectionStatus;
import com.smartlogix.order.domain.BenefitType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record BenefitSelectionResponse(
        Long id,
        Long benefitId,
        String benefitName,
        BenefitType benefitType,
        BigDecimal discountValue,
        int requiredPoints,
        BenefitSelectionStatus status,
        OffsetDateTime selectedAt,
        String orderNumber,
        BigDecimal discountAmount
) {
}