package com.izanami.management_cart_service.exception;

/**
 * Thrown when a lookup by cart id yields no result.
 * Translated to HTTP {@code 404 Not Found} by {@code GlobalExceptionHandler}.
 */
public class CartNotFoundException extends RuntimeException {

    public CartNotFoundException(Long cartId) {
        super("Cart not found: " + cartId);
    }
}
