package com.izanami.management_cart_service.service;

import com.izanami.management_cart_service.dto.AddItemRequest;
import com.izanami.management_cart_service.entity.Cart;
import com.izanami.management_cart_service.entity.CartItem;
import com.izanami.management_cart_service.exception.CartNotFoundException;
import com.izanami.management_cart_service.exception.InvalidCartOperationException;
import com.izanami.management_cart_service.exception.ItemNotFoundException;
import com.izanami.management_cart_service.repository.CartRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Application service that orchestrates the cart use cases.
 *
 * <p>This layer owns:
 * <ul>
 *   <li><b>Validation</b> of the incoming requests (see {@link #validateAddRequest(AddItemRequest)}).</li>
 *   <li><b>Business rules</b>: dedup by {@code productId}, quantity merge semantics,
 *       removal when resulting quantity is non-positive.</li>
 *   <li><b>Transactional boundaries</b>: the class is annotated with
 *       {@link Transactional} (readonly for queries, read-write by default).</li>
 * </ul>
 *
 * <p>All public methods emit structured logs (key=value) via SLF4J. When invoked
 * through the HTTP layer, the {@code traceId} from {@code RequestLoggingFilter} is
 * already in the MDC, so every log line here is automatically correlated with the
 * originating request.
 *
 * <p>Domain errors are signalled via runtime exceptions from
 * {@code com.izanami.management_cart_service.exception}, which are translated into
 * proper HTTP responses by {@code GlobalExceptionHandler}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class CartService {

    private final CartRepository cartRepository;

    /**
     * Creates and persists a new, empty cart.
     *
     * @return the freshly persisted {@link Cart}, with its id already assigned.
     */
    public Cart createCart() {
        log.info("Creating a new cart");
        Cart cart = cartRepository.save(new Cart());
        log.info("Cart created successfully cartId={}", cart.getId());
        return cart;
    }

    /**
     * Fetches a cart by id.
     *
     * @param cartId the cart identifier.
     * @return the persisted cart.
     * @throws CartNotFoundException if no cart with the given id exists.
     */
    @Transactional(readOnly = true)
    public Cart getCart(Long cartId) {
        log.debug("Fetching cart cartId={}", cartId);
        return cartRepository.findById(cartId)
                .orElseThrow(() -> {
                    log.warn("Cart not found cartId={}", cartId);
                    return new CartNotFoundException(cartId);
                });
    }

    /**
     * Adds an item to a cart, honoring the merge and removal semantics.
     *
     * <p>Behavior:
     * <ul>
     *   <li>If no item with the given {@code productId} exists, a new one is created
     *       using the request's name/unitPrice/quantity. The quantity must be positive.</li>
     *   <li>If an item with the same {@code productId} already exists, quantities are
     *       summed ({@code existing + requested}). The {@code name} and {@code unitPrice}
     *       are refreshed with the request values.</li>
     *   <li>If the resulting merged quantity is {@code <= 0}, the item is removed.</li>
     * </ul>
     *
     * @param cartId  id of the target cart.
     * @param request payload with productId/name/unitPrice/quantity; validated before use.
     * @return the persisted cart after the operation.
     * @throws CartNotFoundException         if the cart does not exist.
     * @throws InvalidCartOperationException if the request is missing required fields or
     *                                       has a non-positive quantity for a new item.
     */
    public Cart addItem(Long cartId, AddItemRequest request) {
        log.info("Adding item to cart cartId={} productId={} quantity={}",
                cartId,
                request == null ? null : request.getProductId(),
                request == null ? null : request.getQuantity());
        validateAddRequest(request);
        Cart cart = getCart(cartId);

        Optional<CartItem> existing = cart.findItem(request.getProductId());
        if (existing.isPresent()) {
            CartItem item = existing.get();
            int newQuantity = item.getQuantity() + request.getQuantity();
            log.debug("Merging existing item cartId={} productId={} oldQty={} delta={} newQty={}",
                    cartId, item.getProductId(), item.getQuantity(), request.getQuantity(), newQuantity);
            if (newQuantity <= 0) {
                log.info("Removing item due to non-positive merged quantity cartId={} productId={}",
                        cartId, item.getProductId());
                cart.getItems().remove(item);
            } else {
                item.setQuantity(newQuantity);
                // refresh price/name in case catalog changed — pragmatic choice
                item.setUnitPrice(request.getUnitPrice());
                item.setName(request.getName());
            }
        } else {
            if (request.getQuantity() <= 0) {
                log.warn("Rejecting add: quantity must be > 0 for new item cartId={} productId={} quantity={}",
                        cartId, request.getProductId(), request.getQuantity());
                throw new InvalidCartOperationException("quantity must be greater than zero when adding a new item");
            }
            CartItem item = CartItem.builder()
                    .productId(request.getProductId())
                    .name(request.getName())
                    .unitPrice(request.getUnitPrice())
                    .quantity(request.getQuantity())
                    .cart(cart)
                    .build();
            cart.getItems().add(item);
            log.debug("Added new item cartId={} productId={} quantity={}",
                    cartId, item.getProductId(), item.getQuantity());
        }

        Cart saved = cartRepository.save(cart);
        log.info("Cart persisted after addItem cartId={} itemCount={} subtotal={}",
                saved.getId(), saved.getItems().size(), saved.subtotal());
        return saved;
    }

    /**
     * Sets the <b>absolute</b> quantity of an existing item.
     *
     * <p>If {@code quantity <= 0} the item is removed from the cart. Unlike
     * {@link #addItem}, {@code quantity} is not summed with the current value — it
     * replaces it.
     *
     * @param cartId    id of the target cart.
     * @param productId product to update; must not be null/blank.
     * @param quantity  new absolute quantity; {@code <= 0} removes the item.
     * @return the persisted cart after the update.
     * @throws CartNotFoundException         if the cart does not exist.
     * @throws ItemNotFoundException         if the cart does not contain the product.
     * @throws InvalidCartOperationException if {@code productId} is blank or {@code quantity} is null.
     */
    public Cart updateItemQuantity(Long cartId, String productId, Integer quantity) {
        log.info("Updating item quantity cartId={} productId={} quantity={}", cartId, productId, quantity);
        if (productId == null || productId.isBlank()) {
            throw new InvalidCartOperationException("productId cannot be null or blank");
        }
        if (quantity == null) {
            throw new InvalidCartOperationException("quantity cannot be null");
        }

        Cart cart = getCart(cartId);
        CartItem item = cart.findItem(productId)
                .orElseThrow(() -> {
                    log.warn("Item not found on update cartId={} productId={}", cartId, productId);
                    return new ItemNotFoundException(cartId, productId);
                });

        if (quantity <= 0) {
            log.info("Removing item due to non-positive quantity cartId={} productId={}", cartId, productId);
            cart.getItems().remove(item);
        } else {
            item.setQuantity(quantity);
        }
        Cart saved = cartRepository.save(cart);
        log.info("Cart persisted after updateItemQuantity cartId={} itemCount={} subtotal={}",
                saved.getId(), saved.getItems().size(), saved.subtotal());
        return saved;
    }

    /**
     * Removes an item from a cart.
     *
     * @param cartId    id of the target cart.
     * @param productId product to remove; must not be null/blank.
     * @return the persisted cart without the removed item.
     * @throws CartNotFoundException         if the cart does not exist.
     * @throws ItemNotFoundException         if the cart does not contain the product.
     * @throws InvalidCartOperationException if {@code productId} is blank.
     */
    public Cart removeItem(Long cartId, String productId) {
        log.info("Removing item cartId={} productId={}", cartId, productId);
        if (productId == null || productId.isBlank()) {
            throw new InvalidCartOperationException("productId cannot be null or blank");
        }
        Cart cart = getCart(cartId);
        CartItem item = cart.findItem(productId)
                .orElseThrow(() -> {
                    log.warn("Item not found on remove cartId={} productId={}", cartId, productId);
                    return new ItemNotFoundException(cartId, productId);
                });
        cart.getItems().remove(item);
        Cart saved = cartRepository.save(cart);
        log.info("Cart persisted after removeItem cartId={} itemCount={} subtotal={}",
                saved.getId(), saved.getItems().size(), saved.subtotal());
        return saved;
    }

    /**
     * Validates the {@link AddItemRequest} before any mutation takes place.
     * All violations are converted to {@link InvalidCartOperationException},
     * which in turn becomes an HTTP 400 via {@code GlobalExceptionHandler}.
     */
    private void validateAddRequest(AddItemRequest request) {
        if (request == null) {
            throw new InvalidCartOperationException("request body is required");
        }
        if (request.getProductId() == null || request.getProductId().isBlank()) {
            throw new InvalidCartOperationException("productId cannot be null or blank");
        }
        if (request.getName() == null || request.getName().isBlank()) {
            throw new InvalidCartOperationException("name cannot be null or blank");
        }
        if (request.getUnitPrice() == null) {
            throw new InvalidCartOperationException("unitPrice cannot be null");
        }
        if (request.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidCartOperationException("unitPrice cannot be negative");
        }
        if (request.getQuantity() == null) {
            throw new InvalidCartOperationException("quantity cannot be null");
        }
    }
}
