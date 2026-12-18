package com.trippulse.context.client;

public class WikipediaDegradedException extends RuntimeException {

    public WikipediaDegradedException(String message) {
        super(message);
    }

    public WikipediaDegradedException(String message, Throwable cause) {
        super(message, cause);
    }
}
