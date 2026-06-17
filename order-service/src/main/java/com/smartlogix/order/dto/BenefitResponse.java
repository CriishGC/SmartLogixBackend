package com.smartlogix.order.dto;

public record BenefitResponse(
        Long id,
        String name,
        String description,
        int requiredPoints,
        boolean active
) {
}