package com.smartlogix.shipment.dto;

public record ShipmentRouteResponse(
        String trackingCode,
        String destinationAddress,
        Double originLatitude,
        Double originLongitude,
        Double destinationLatitude,
        Double destinationLongitude,
        Double distanceKm,
        Long estimatedDurationMinutes,
        String routeGeometry,
        String mapStatus,
        String mapError,
        String provider
) {
}
