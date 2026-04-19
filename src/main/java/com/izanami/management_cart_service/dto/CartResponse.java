package com.izanami.management_cart_service.dto;

import com.izanami.management_cart_service.entity.Cart;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Immutable projection of a {@link Cart} returned in HTTP responses.
 *
 * <p>Exposes the cart id, the list of items (as {@link CartItemResponse}) and the
 * computed {@code subtotal}. Instances are built via {@link #from(Cart)}.
 */
@Value
@Builder
@AllArgsConstructor
@Schema(description = "Representation of a shopping cart with its items and computed subtotal")
public class CartResponse {

    @Schema(description = "Cart identifier", example = "1")
    Long id;

    @Schema(description = "Items contained in the cart")
    List<CartItemResponse> items;

    @Schema(description = "Sum of lineTotal for all items, rounded to 2 decimals HALF_UP", example = "30.29")
    BigDecimal subtotal;

    public static CartResponse from(Cart cart) {
        List<CartItemResponse> items = cart.getItems().stream()
                .map(CartItemResponse::from)
                .collect(Collectors.toList());
        return new CartResponse(cart.getId(), items, cart.subtotal());
    }
}
