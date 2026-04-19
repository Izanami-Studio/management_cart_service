package com.izanami.management_cart_service.service;

import com.izanami.management_cart_service.dto.AddItemRequest;
import com.izanami.management_cart_service.entity.Cart;
import com.izanami.management_cart_service.entity.CartItem;
import com.izanami.management_cart_service.exception.InvalidCartOperationException;
import com.izanami.management_cart_service.repository.CartRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pure unit tests for {@link CartService}. The repository is mocked so these
 * tests don't depend on Spring context or a database.
 */
class CartServiceTest {

    private CartRepository cartRepository;
    private CartService cartService;

    @BeforeEach
    void setUp() {
        cartRepository = mock(CartRepository.class);
        cartService = new CartService(cartRepository);

        // auto-assign id and echo back on save
        AtomicLong idGen = new AtomicLong(1);
        when(cartRepository.save(any(Cart.class))).thenAnswer(invocation -> {
            Cart c = invocation.getArgument(0);
            if (c.getId() == null) {
                c.setId(idGen.getAndIncrement());
            }
            return c;
        });
    }

    @Test
    void addItem_shouldAddNewItemToCart() {
        Cart cart = new Cart();
        cart.setId(10L);
        when(cartRepository.findById(10L)).thenReturn(Optional.of(cart));

        AddItemRequest request = new AddItemRequest(
                "SKU-1", "Widget", new BigDecimal("9.99"), 2
        );

        Cart result = cartService.addItem(10L, request);

        assertEquals(1, result.getItems().size());
        CartItem item = result.getItems().get(0);
        assertEquals("SKU-1", item.getProductId());
        assertEquals("Widget", item.getName());
        assertEquals(2, item.getQuantity());
        assertEquals(new BigDecimal("9.99"), item.getUnitPrice());
    }

    @Test
    void addItem_shouldMergeQuantityWhenProductAlreadyExists() {
        Cart cart = new Cart();
        cart.setId(10L);
        CartItem existing = new CartItem("SKU-1", "Widget", new BigDecimal("9.99"), 1);
        existing.setCart(cart);
        cart.getItems().add(existing);

        when(cartRepository.findById(10L)).thenReturn(Optional.of(cart));

        Cart result = cartService.addItem(10L, new AddItemRequest(
                "SKU-1", "Widget", new BigDecimal("9.99"), 3
        ));

        assertEquals(1, result.getItems().size(), "duplicated product should be merged, not duplicated");
        assertEquals(4, result.getItems().get(0).getQuantity());
    }

    @Test
    void updateItemQuantity_shouldChangeQuantity() {
        Cart cart = new Cart();
        cart.setId(10L);
        CartItem existing = new CartItem("SKU-1", "Widget", new BigDecimal("9.99"), 1);
        existing.setCart(cart);
        cart.getItems().add(existing);
        when(cartRepository.findById(10L)).thenReturn(Optional.of(cart));

        Cart result = cartService.updateItemQuantity(10L, "SKU-1", 7);

        assertEquals(1, result.getItems().size());
        assertEquals(7, result.getItems().get(0).getQuantity());
    }

    @Test
    void updateItemQuantity_shouldRemoveItemWhenQuantityIsZeroOrLess() {
        Cart cart = new Cart();
        cart.setId(10L);
        CartItem existing = new CartItem("SKU-1", "Widget", new BigDecimal("9.99"), 1);
        existing.setCart(cart);
        cart.getItems().add(existing);
        when(cartRepository.findById(10L)).thenReturn(Optional.of(cart));

        Cart result = cartService.updateItemQuantity(10L, "SKU-1", 0);

        assertTrue(result.getItems().isEmpty(), "item should be removed when quantity <= 0");
    }

    @Test
    void subtotal_shouldSumLineTotalsUsingBigDecimal() {
        Cart cart = new Cart();
        cart.setId(10L);
        cart.getItems().add(new CartItem("SKU-1", "A", new BigDecimal("10.00"), 2)); // 20.00
        cart.getItems().add(new CartItem("SKU-2", "B", new BigDecimal("3.33"), 3));  // 9.99
        cart.getItems().add(new CartItem("SKU-3", "C", new BigDecimal("0.10"), 3));  // 0.30

        BigDecimal subtotal = cart.subtotal();

        assertEquals(new BigDecimal("30.29"), subtotal);
    }

    @Test
    void addItem_shouldRejectNullProductId() {
        Cart cart = new Cart();
        cart.setId(10L);
        when(cartRepository.findById(10L)).thenReturn(Optional.of(cart));

        AddItemRequest request = new AddItemRequest(null, "X", new BigDecimal("1"), 1);

        assertThrows(InvalidCartOperationException.class,
                () -> cartService.addItem(10L, request));
    }
}
