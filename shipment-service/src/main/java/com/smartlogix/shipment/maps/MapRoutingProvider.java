package com.smartlogix.shipment.maps;

public interface MapRoutingProvider {

    MapRoute calculateRoute(String destinationAddress);
}
