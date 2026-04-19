package com.izanami.management_cart_service.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Aggregate root of the shopping cart domain.
 *
 * <p>A cart is the unit of purchase intent: it groups a set of {@link CartItem}s
 * and is able to compute its own monetary subtotal. The aggregate enforces two
 * invariants collaboratively with {@code CartService}:
 * <ul>
 *   <li>The cart never contains two items with the same {@code productId} — see
 *       {@link #findItem(String)}.</li>
 *   <li>Monetary sums are computed with {@link BigDecimal} to avoid floating-point
 *       errors — see {@link #subtotal()}.</li>
 * </ul>
 *
 * <p>Persistence: mapped to the {@code carts} table. Items are owned by the cart
 * via a bidirectional {@code @OneToMany} with cascade-all and orphan-removal, so
 * removing a {@link CartItem} from {@link #getItems()} also deletes it from the DB.
 */
@Entity
@Table(name = "carts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Cart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToMany(mappedBy = "cart", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Builder.Default
    private List<CartItem> items = new ArrayList<>();

    /**
     * Returns the item matching the given {@code productId}, if present.
     *
     * @param productId external product identifier; must not be {@code null}.
     * @return the matching item, or {@link Optional#empty()} if this cart does not contain it.
     * @throws NullPointerException if {@code productId} is {@code null}.
     */
    public Optional<CartItem> findItem(String productId) {
        Objects.requireNonNull(productId, "productId cannot be null");
        return items.stream()
                .filter(i -> productId.equals(i.getProductId()))
                .findFirst();
    }

    /**
     * Computes the cart subtotal.
     *
     * <p>Implementation notes:
     * <ul>
     *   <li>All multiplications and additions use {@link BigDecimal} end-to-end — no
     *       intermediate {@code double}/{@code float} conversions happen.</li>
     *   <li>The result is rounded <b>once, at the end</b>, to scale 2 with
     *       {@link RoundingMode#HALF_UP}, which is the standard monetary rounding.</li>
     *   <li>An empty cart returns {@code 0.00}.</li>
     * </ul>
     *
     * @return the sum of {@code unitPrice * quantity} over all items, scaled to 2 decimals.
     */
    public BigDecimal subtotal() {
        BigDecimal total = BigDecimal.ZERO;
        for (CartItem item : items) {
            total = total.add(item.lineTotal());
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }
}
