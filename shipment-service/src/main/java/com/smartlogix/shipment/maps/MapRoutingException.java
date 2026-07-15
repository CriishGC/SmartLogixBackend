package com.smartlogix.shipment.maps;

public class MapRoutingException extends RuntimeException {

    public MapRoutingException(String message) {
        super(message);
    }

    public MapRoutingException(String message, Throwable cause) {
        super(message, cause);
    }
}
