package com.izanami.management_cart_service.repository;

import com.izanami.management_cart_service.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data repository for the {@link Cart} aggregate.
 *
 * <p>Provides the standard CRUD operations inherited from {@link JpaRepository}
 * ({@code save}, {@code findById}, {@code delete}, ...). {@link com.izanami.management_cart_service.entity.CartItem}
 * instances are persisted/removed transitively through the cart via JPA cascade,
 * so no dedicated item repository is needed.
 */
public interface CartRepository extends JpaRepository<Cart, Long> {
}
