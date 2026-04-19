-- =============================================================================
-- Seed data for the Management Cart Service (H2 in-memory)
--
-- This script is executed automatically by Spring Boot on application start,
-- AFTER Hibernate has created the schema (requires
-- `spring.jpa.defer-datasource-initialization=true` in application.yaml).
--
-- It provisions three carts that cover the most relevant states for local
-- exploration and for the exercise hooks described in the README:
--
--   cart 1 -> typical populated cart (multiple products, mixed quantities)
--   cart 2 -> subtotal precision showcase (hits the BigDecimal rounding path)
--   cart 3 -> empty cart (edge case / zero subtotal)
--
-- Identity columns are left to auto-generate, so ids are assigned in insertion
-- order (1, 2, 3 for carts; 1..N for items).
-- =============================================================================

-- Make the script idempotent: running it twice (e.g. after a restart with
-- `spring.sql.init.mode=always`) must not duplicate rows.
DELETE FROM cart_items;
DELETE FROM carts;
ALTER TABLE carts ALTER COLUMN id RESTART WITH 1;
ALTER TABLE cart_items ALTER COLUMN id RESTART WITH 1;

-- -----------------------------------------------------------------------------
-- Cart 1: typical populated cart
-- Expected subtotal: 19.90*1 + 2.50*4 + 49.00*1 = 78.90
-- -----------------------------------------------------------------------------
INSERT INTO carts (id) VALUES (1);
INSERT INTO cart_items (product_id, name,        unit_price, quantity, cart_id)
VALUES                 ('SKU-001', 'Book',        19.9000,    1,        1),
                       ('SKU-002', 'Pen',          2.5000,    4,        1),
                       ('SKU-003', 'Notebook',    49.0000,    1,        1);

-- -----------------------------------------------------------------------------
-- Cart 2: subtotal precision showcase (BigDecimal HALF_UP rounding)
-- line totals: 10.00*2 + 3.33*3 + 0.10*3 = 20.00 + 9.99 + 0.30 = 30.29
-- -----------------------------------------------------------------------------
INSERT INTO carts (id) VALUES (2);
INSERT INTO cart_items (product_id, name,        unit_price, quantity, cart_id)
VALUES                 ('SKU-A',   'Alpha',      10.0000,    2,        2),
                       ('SKU-B',   'Beta',        3.3300,    3,        2),
                       ('SKU-C',   'Gamma',       0.1000,    3,        2);

-- -----------------------------------------------------------------------------
-- Cart 3: empty cart (useful as a POST /carts/3/items target during testing)
-- -----------------------------------------------------------------------------
INSERT INTO carts (id) VALUES (3);

-- Keep the identity sequences in sync with the explicit ids above, so that any
-- subsequent `POST /carts` starts assigning from 4 onward.
ALTER TABLE carts ALTER COLUMN id RESTART WITH 4;
