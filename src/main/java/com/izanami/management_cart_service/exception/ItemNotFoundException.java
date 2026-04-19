package com.izanami.management_cart_service.exception;

/**
 * Thrown when an operation targets a product that is not present in the cart.
 * Translated to HTTP {@code 404 Not Found} by {@code GlobalExceptionHandler}.
 */
public class ItemNotFoundException extends RuntimeException {

    public ItemNotFoundException(Long cartId, String productId) {
        super("Item '" + productId + "' not found in cart " + cartId);
    }
}
