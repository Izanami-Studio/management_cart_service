package com.izanami.management_cart_service.controller;

import com.izanami.management_cart_service.dto.AddItemRequest;
import com.izanami.management_cart_service.dto.CartResponse;
import com.izanami.management_cart_service.dto.UpdateQuantityRequest;
import com.izanami.management_cart_service.entity.Cart;
import com.izanami.management_cart_service.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST facade for the cart domain.
 *
 * <p>This controller is intentionally thin: it only handles HTTP concerns
 * (path/method mapping, status codes, request/response serialization) and
 * delegates all business logic to {@link CartService}. Domain exceptions bubble
 * up and are translated to HTTP error responses by
 * {@code GlobalExceptionHandler}.
 *
 * <p>The API is documented with Swagger annotations and exposed at
 * {@code /swagger-ui.html} (OpenAPI JSON at {@code /v3/api-docs}).
 *
 * <p>Every endpoint logs an HTTP entry line; the {@code traceId} from the MDC
 * (populated by {@code RequestLoggingFilter}) correlates it with the subsequent
 * service-level logs.
 */
@Slf4j
@RestController
@RequestMapping("/carts")
@RequiredArgsConstructor
@Tag(name = "Carts", description = "Shopping cart management operations")
public class CartController {

    private final CartService cartService;

    @Operation(summary = "Create a new empty cart")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Cart created",
                    content = @Content(schema = @Schema(implementation = CartResponse.class)))
    })
    @PostMapping
    public ResponseEntity<CartResponse> createCart() {
        log.info("HTTP POST /carts");
        Cart cart = cartService.createCart();
        return ResponseEntity.status(HttpStatus.CREATED).body(CartResponse.from(cart));
    }

    @Operation(summary = "Get a cart by its id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart found",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "404", description = "Cart not found", content = @Content)
    })
    @GetMapping("/{id}")
    public ResponseEntity<CartResponse> getCart(@PathVariable Long id) {
        log.info("HTTP GET /carts/{}", id);
        Cart cart = cartService.getCart(id);
        return ResponseEntity.ok(CartResponse.from(cart));
    }

    @Operation(summary = "Add an item to a cart (merges quantity if product already present)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Item added / merged",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request body", content = @Content),
            @ApiResponse(responseCode = "404", description = "Cart not found", content = @Content)
    })
    @PostMapping("/{id}/items")
    public ResponseEntity<CartResponse> addItem(@PathVariable Long id, @RequestBody AddItemRequest request) {
        log.info("HTTP POST /carts/{}/items body={}", id, request);
        Cart cart = cartService.addItem(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(CartResponse.from(cart));
    }

    @Operation(summary = "Set the absolute quantity for an item (removes it if quantity <= 0)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cart updated",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content),
            @ApiResponse(responseCode = "404", description = "Cart or item not found", content = @Content)
    })
    @PutMapping("/{id}/items/{productId}")
    public ResponseEntity<CartResponse> updateItem(@PathVariable Long id,
                                                   @PathVariable String productId,
                                                   @RequestBody UpdateQuantityRequest request) {
        log.info("HTTP PUT /carts/{}/items/{} body={}", id, productId, request);
        Cart cart = cartService.updateItemQuantity(id, productId, request == null ? null : request.getQuantity());
        return ResponseEntity.ok(CartResponse.from(cart));
    }

    @Operation(summary = "Remove an item from the cart")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Item removed",
                    content = @Content(schema = @Schema(implementation = CartResponse.class))),
            @ApiResponse(responseCode = "404", description = "Cart or item not found", content = @Content)
    })
    @DeleteMapping("/{id}/items/{productId}")
    public ResponseEntity<CartResponse> removeItem(@PathVariable Long id,
                                                   @PathVariable String productId) {
        log.info("HTTP DELETE /carts/{}/items/{}", id, productId);
        Cart cart = cartService.removeItem(id, productId);
        return ResponseEntity.ok(CartResponse.from(cart));
    }
}
