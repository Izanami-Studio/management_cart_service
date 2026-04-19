package com.izanami.management_cart_service.exception;

/**
 * Thrown when a cart operation would violate a business rule or carries invalid input.
 * Translated to HTTP {@code 400 Bad Request} by {@code GlobalExceptionHandler}.
 */
public class InvalidCartOperationException extends RuntimeException {

    public InvalidCartOperationException(String message) {
        super(message);
    }
}
