package com.trippulse.context.client;

public class PlacesProviderException extends RuntimeException {

    public PlacesProviderException(String message) {
        super(message);
    }

    public PlacesProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
