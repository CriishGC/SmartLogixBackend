package com.smartlogix.shipment.maps;

public record MapRoute(
        GeoPoint origin,
        GeoPoint destination,
        double distanceKm,
        long estimatedDurationMinutes,
        String geometryGeoJson
) {
}
