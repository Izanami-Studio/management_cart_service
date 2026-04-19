package com.izanami.management_cart_service.dto;

import com.izanami.management_cart_service.entity.CartItem;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Value;

import java.math.BigDecimal;

/**
 * Immutable projection of a {@link CartItem} returned in HTTP responses.
 *
 * <p>Includes the derived {@code lineTotal} so clients do not need to recompute it.
 * Instances are built via {@link #from(CartItem)}.
 */
@Value
@Builder
@AllArgsConstructor
@Schema(description = "Item contained in a cart, including its computed line total")
public class CartItemResponse {

    @Schema(description = "External product identifier", example = "SKU-1")
    String productId;

    @Schema(description = "Product name", example = "Widget")
    String name;

    @Schema(description = "Unit price", example = "9.99")
    BigDecimal unitPrice;

    @Schema(description = "Quantity of this product in the cart", example = "2")
    int quantity;

    @Schema(description = "unitPrice * quantity", example = "19.98")
    BigDecimal lineTotal;

    public static CartItemResponse from(CartItem item) {
        return new CartItemResponse(
                item.getProductId(),
                item.getName(),
                item.getUnitPrice(),
                item.getQuantity(),
                item.lineTotal()
        );
    }
}
