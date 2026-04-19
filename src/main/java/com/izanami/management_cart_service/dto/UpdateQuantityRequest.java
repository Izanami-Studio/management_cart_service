package com.izanami.management_cart_service.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for {@code PUT /carts/{id}/items/{productId}}.
 *
 * <p>{@code quantity} is the <b>absolute</b> target value, not a delta.
 * A value of {@code <= 0} removes the item from the cart.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Payload to set the absolute quantity of an existing item")
public class UpdateQuantityRequest {

    @Schema(description = "New absolute quantity (<= 0 removes the item)", example = "5", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer quantity;
}
