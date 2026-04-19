package com.izanami.management_cart_service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Request body for {@code POST /carts/{id}/items}.
 *
 * <p>Carries all the attributes needed to either create a new {@code CartItem}
 * or merge quantity into an existing one. Validation is performed by the service
 * layer (see {@code CartService#validateAddRequest}).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Payload to add a new item into a cart (or increment an existing one)")
public class AddItemRequest {

    @Schema(description = "External product identifier", example = "SKU-1", requiredMode = Schema.RequiredMode.REQUIRED)
    private String productId;

    @Schema(description = "Human-readable product name", example = "Widget", requiredMode = Schema.RequiredMode.REQUIRED)
    private String name;

    @Schema(description = "Unit price of the product (non-negative)", example = "9.99", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal unitPrice;

    @Schema(description = "Quantity to add; can be negative to decrement an existing item", example = "2", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer quantity;
}
