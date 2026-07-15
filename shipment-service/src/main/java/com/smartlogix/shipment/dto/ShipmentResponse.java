package com.smartlogix.shipment.dto;

import com.smartlogix.shipment.domain.ShipmentStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record ShipmentResponse(
        String trackingCode,
        String orderNumber,
        String customerUsername,
        String destinationAddress,
        int totalUnits,
        String carrier,
        String routeCode,
        LocalDate estimatedDeliveryDate,
        ShipmentStatus status,
        OffsetDateTime createdAt,
        Double distanceKm,
        Long estimatedDurationMinutes,
        String mapStatus
) {}
