package com.izanami.management_cart_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.math.BigDecimal;

/**
 * Line item inside a {@link Cart}.
 *
 * <p>Denormalized on purpose: the product name and unit price are copied from the
 * catalog into the cart at "add" time, so cart behavior does not depend on a live
 * product service. On a merge (same {@code productId} added again), the service layer
 * refreshes {@code name} and {@code unitPrice} with the latest request values.
 *
 * <p>A {@link CartItem} is part of the {@link Cart} aggregate: it is not meant to
 * exist independently and does not expose its own repository.
 *
 * <p>{@code @ToString} excludes {@code cart} to avoid infinite recursion in the
 * bidirectional association.
 */
@Entity
@Table(name = "cart_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "cart")
public class CartItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String productId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(nullable = false)
    private int quantity;

    @ManyToOne
    @JoinColumn(name = "cart_id")
    private Cart cart;

    /**
     * Convenience constructor for business code that creates a brand-new item
     * without an assigned id and outside of any builder.
     */
    public CartItem(String productId, String name, BigDecimal unitPrice, int quantity) {
        this.productId = productId;
        this.name = name;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
    }

    /**
     * @return {@code unitPrice * quantity} as an unrounded {@link BigDecimal}. The
     * final monetary rounding is applied by {@link Cart#subtotal()}.
     */
    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}
