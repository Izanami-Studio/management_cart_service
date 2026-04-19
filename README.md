# Management Cart Service

A production-like backend service for managing shopping carts in an e-commerce platform.
Built with Spring Boot, Spring Data JPA and an in-memory H2 database.

This document is intentionally verbose and self-contained: it describes behavior, rules,
endpoints and data contracts so that a reader (human or AI) can understand or extend
the system **without reading the source code**.

---

## 1. Project Overview

- **What it does**: exposes a small REST API to create carts, add/remove/update items
  inside carts, and compute the cart subtotal.
- **Role in e-commerce**: this service owns the *shopping cart* aggregate. Other services
  (catalog, checkout, pricing) are expected to call into it when a customer interacts with
  their cart. It does not own products, inventory or payments.
- **Scope**: deliberately minimal. No users, no sessions, no checkout, no discounts.
  The idea is to model the *cart domain* cleanly.

### Tech Stack

- Java 17+ (tested with JDK 25)
- Spring Boot 4 (Web MVC, Data JPA)
- H2 in-memory database
- Maven
- Lombok (boilerplate reduction: `@Getter`, `@Setter`, `@Data`, `@Value`, `@Builder`, `@RequiredArgsConstructor`, `@Slf4j`)
- SLF4J + Logback for structured logging
- springdoc-openapi (Swagger UI / OpenAPI 3)
- JUnit 5 + Mockito (test)

### Running the project

```bash
./mvnw spring-boot:run
```

The service starts on `http://localhost:8080`.

- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`
- **H2 console**: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:cartdb`, user `sa`, empty password)

### Running tests

```bash
./mvnw test
```

### Seed data

On every application start the script `src/main/resources/data.sql` populates the
H2 database with three sample carts, so the API is immediately usable without
having to create data by hand:

| Cart id | Contents                                                      | Subtotal |
|--------:|---------------------------------------------------------------|---------:|
| `1`     | Book (x1), Pen (x4), Notebook (x1)                            | `78.90`  |
| `2`     | Alpha `10.00` (x2), Beta `3.33` (x3), Gamma `0.10` (x3) — shows `BigDecimal` rounding | `30.29`  |
| `3`     | empty cart (ready to receive items)                           | `0.00`   |

The mechanism relies on two `application.yaml` properties:

- `spring.jpa.defer-datasource-initialization: true` — makes `data.sql` run
  **after** Hibernate creates the schema.
- `spring.sql.init.mode: always` — always execute SQL init scripts (the default
  when an embedded DB like H2 is detected, set explicitly for clarity).

The script is idempotent: it first clears both tables and resets the identity
sequences, so restarts always yield the same deterministic state. After the
seed, new `POST /carts` requests continue the id sequence from `4` onward.

Quick smoke test:

```bash
curl -s http://localhost:8080/carts/1
curl -s http://localhost:8080/carts/2
curl -s http://localhost:8080/carts/3
```

---

## 2. Architecture Explanation

The project follows a classic layered architecture. Each layer has a single responsibility:

| Layer | Package | Responsibility |
|-------|---------|----------------|
| **Controller** | `controller` | HTTP concerns only: parse requests, call the service, map to response DTOs, set HTTP status. No business logic. |
| **Service** | `service` | Orchestrates business rules: validation, mutation of the cart aggregate, transactional boundaries. |
| **Repository** | `repository` | Persistence concerns. `CartRepository` extends Spring Data's `JpaRepository<Cart, Long>`. |
| **Entity** | `entity` | JPA entities that map to DB tables: `Cart`, `CartItem`. Contains aggregate behavior (e.g. `subtotal()`, `findItem()`). |
| **DTO** | `dto` | Request/response shapes decoupled from entities: `AddItemRequest`, `UpdateQuantityRequest`, `CartResponse`, `CartItemResponse`. |
| **Exception** | `exception` | Domain exceptions (`CartNotFoundException`, `ItemNotFoundException`, `InvalidCartOperationException`) and the `GlobalExceptionHandler` (`@RestControllerAdvice`). |
| **Config** | `config` | Application-wide beans. Currently holds `OpenApiConfig`, which customizes the OpenAPI metadata (title, description, version). |

### Request flow

```
HTTP -> CartController -> CartService -> CartRepository -> H2
                                  |
                                  v
                              Cart entity (aggregate)
                                  |
                                  v
                            CartResponse DTO -> HTTP
```

---

## 3. Data Model

### Cart

- `id` (`Long`) — database-generated identifier.
- `items` (`List<CartItem>`) — items in the cart. Always non-null (may be empty).
  Managed as a `@OneToMany` with `cascade = ALL` and `orphanRemoval = true`, so removing
  an item from the list also removes it from the DB.

Aggregate operations:

- `findItem(productId)` — returns the item matching `productId`, if any.
- `subtotal()` — sums `unitPrice * quantity` over all items, returning a `BigDecimal`
  rounded to **2 decimal places** using `HALF_UP`.

### CartItem

- `productId` (`String`, required) — external product identifier (e.g. `"SKU-123"`).
- `name` (`String`, required) — human-readable product name (denormalized into the cart).
- `unitPrice` (`BigDecimal`, required, non-negative) — price per unit, stored with scale 4.
- `quantity` (`int`, required, > 0 while stored) — number of units.
- `lineTotal()` — convenience: `unitPrice * quantity`.

The `CartItem` is part of the `Cart` aggregate. It must not exist independently
from a `Cart`.

---

## 4. Business Rules

### Adding an item (`POST /carts/{id}/items`)

- If **no** item with the same `productId` exists in the cart:
  - `quantity` must be `> 0`, otherwise the operation is rejected (`400`).
  - A new `CartItem` is created with the provided `productId`, `name`, `unitPrice`,
    and `quantity`.
- If **an** item with the same `productId` already exists:
  - The quantities are summed: `newQuantity = existing.quantity + request.quantity`.
    The `request.quantity` can be negative (e.g. `-1` to decrement).
  - If `newQuantity <= 0`, the item is **removed** from the cart.
  - Otherwise, the quantity is updated and `name`/`unitPrice` are refreshed from the
    request (pragmatic: cart reflects the latest catalog values sent by the caller).
- A cart **never contains two items with the same `productId`**.

### Updating quantity (`PUT /carts/{id}/items/{productId}`)

- `quantity` is the **absolute** target value, not a delta.
- If `quantity <= 0`, the item is removed from the cart.
- If the item does not exist, a `404` is returned.

### Removing an item (`DELETE /carts/{id}/items/{productId}`)

- Removes the item if it exists.
- Returns `404` if the cart or the item does not exist.

### Subtotal calculation

- `subtotal = sum(item.unitPrice * item.quantity)` for every item.
- Computed with `BigDecimal` to avoid floating-point precision errors.
- Normalized to scale `2` with `RoundingMode.HALF_UP`.
- An empty cart has subtotal `0.00`.

---

## 5. API Endpoints

Base path: `/carts`. All payloads are JSON (`application/json`).

### `POST /carts`

Create a new, empty cart.

- **Response** `201 Created`

```json
{
  "id": 1,
  "items": [],
  "subtotal": 0.00
}
```

### `GET /carts/{id}`

Retrieve a cart.

- **Response** `200 OK` — cart JSON.
- `404 Not Found` if the cart does not exist.

### `POST /carts/{id}/items`

Add an item (or merge quantity into an existing one).

- **Request body**:

```json
{
  "productId": "SKU-1",
  "name": "Widget",
  "unitPrice": 9.99,
  "quantity": 2
}
```

- **Response** `201 Created` — the updated cart.
- `400 Bad Request` on invalid input.
- `404 Not Found` if the cart doesn't exist.

### `PUT /carts/{id}/items/{productId}`

Set the absolute quantity for a product already in the cart.

- **Request body**:

```json
{ "quantity": 5 }
```

- **Response** `200 OK` — updated cart. If the resulting quantity is `<= 0`, the item
  is removed and the cart returned without it.
- `400 Bad Request` if the quantity is null or productId is blank.
- `404 Not Found` if either the cart or the item doesn't exist.

### `DELETE /carts/{id}/items/{productId}`

Remove an item.

- **Response** `200 OK` — updated cart.
- `404 Not Found` if the cart or the item doesn't exist.

### Error response shape

```json
{
  "timestamp": "2025-01-01T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "unitPrice cannot be null"
}
```

### OpenAPI / Swagger

The API is self-documented via `springdoc-openapi`:

- Interactive UI: `GET /swagger-ui.html`
- Machine-readable spec: `GET /v3/api-docs`

Controllers and DTOs are annotated with `@Tag`, `@Operation`, `@ApiResponse(s)` and
`@Schema` so the generated documentation includes summaries, response codes, and field
descriptions/examples.

---

## 5.1 Logging & Traceability

The service uses **SLF4J** (via Lombok's `@Slf4j`) with Logback. Logs follow a
**structured, key=value** style that is friendly to log aggregators (ELK, Loki,
Datadog).

### Correlation / trace id

Every incoming HTTP request is processed by `RequestLoggingFilter`, which:

- Reuses the incoming `X-Trace-Id` header if present, otherwise generates a
  fresh UUID.
- Stores `traceId`, `method` and `path` in the SLF4J **MDC**, so every log line
  emitted while handling the request automatically carries those fields.
- Emits a `request-in` log at the start and a `request-out` log at the end,
  including the HTTP status and total duration in milliseconds.
- Echoes the trace id back to the caller in the `X-Trace-Id` response header,
  enabling end-to-end correlation across services.

### Log pattern

```
%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level [%thread] [traceId=%X{traceId:-} method=%X{method:-} path=%X{path:-}] %logger{36} - %msg%n
```

Example (single request, same `traceId` on every line):

```
2026-04-19 14:00:11.101 INFO  [http-nio-8080-exec-1] [traceId=8f3e... method=POST path=/carts/1/items] c.i.m.c.RequestLoggingFilter - request-in method=POST path=/carts/1/items query=
2026-04-19 14:00:11.104 INFO  [http-nio-8080-exec-1] [traceId=8f3e... method=POST path=/carts/1/items] c.i.m.controller.CartController    - HTTP POST /carts/1/items body=AddItemRequest(productId=SKU-1, ...)
2026-04-19 14:00:11.110 INFO  [http-nio-8080-exec-1] [traceId=8f3e... method=POST path=/carts/1/items] c.i.m.service.CartService          - Adding item to cart cartId=1 productId=SKU-1 quantity=2
2026-04-19 14:00:11.118 INFO  [http-nio-8080-exec-1] [traceId=8f3e... method=POST path=/carts/1/items] c.i.m.service.CartService          - Cart persisted after addItem cartId=1 itemCount=1 subtotal=19.98
2026-04-19 14:00:11.120 INFO  [http-nio-8080-exec-1] [traceId=8f3e... method=POST path=/carts/1/items] c.i.m.c.RequestLoggingFilter - request-out method=POST path=/carts/1/items status=201 durationMs=19
```

### Log levels

- `INFO` — high-level business operations (cart created, item added, cart persisted, request-in/request-out).
- `DEBUG` — internal details (merges, deltas) for troubleshooting.
- `WARN` — validation failures, missing resources (`CartNotFoundException`, `ItemNotFoundException`).
- `ERROR` — unexpected/unhandled exceptions caught by `GlobalExceptionHandler`.

Pattern and levels are configurable in `application.yaml` under `logging.*`.

---

## 6. Financial Logic

- **All monetary values use `java.math.BigDecimal`.** This is mandatory to avoid
  the precision artifacts of `double`/`float` (e.g. `0.1 + 0.2 != 0.3`).
- `unitPrice` is stored with scale `4` in the DB to accommodate currencies and
  fine-grained prices without premature rounding.
- `subtotal()` performs all multiplications and additions with `BigDecimal`, and only
  rounds **once at the end** to scale `2` with `HALF_UP`. This is the standard monetary
  rounding and prevents accumulated rounding drift.
- Never convert `BigDecimal` to `double` for arithmetic.

Example:

- Items: `[(10.00, x2), (3.33, x3), (0.10, x3)]`
- Line totals: `20.00 + 9.99 + 0.30 = 30.29`
- Result: `30.29` (exact)

---

## 7. Validation Rules

Invalid requests return `400 Bad Request` with a meaningful message and do **not**
crash the application.

For `POST /carts/{id}/items`:

- `productId`: required, non-null, non-blank.
- `name`: required, non-null, non-blank.
- `unitPrice`: required, non-null, non-negative.
- `quantity`: required, non-null. Must be `> 0` when adding a brand new product.
  Can be negative when merging into an existing item (acts as a decrement).

For `PUT /carts/{id}/items/{productId}`:

- `productId` path variable: non-null, non-blank.
- `quantity`: required, non-null. May be `<= 0` (triggers removal).

Malformed JSON is also handled and returns a `400` with `"Malformed JSON request"`.

---

## 8. Known Limitations / Technical Debt

These are intentional realistic imperfections:

- **No caching.** Every read hits the database.
- **No concurrency control.** Two parallel `addItem` calls on the same cart can race
  (no optimistic locking, no `@Version` on the entity).
- **Basic validation only.** No Bean Validation (`jakarta.validation` / `@Valid`);
  validation is done manually in the service layer.
- **No pagination** for items (carts are assumed small).
- **No currency field.** Prices are a bare `BigDecimal`; the service is effectively
  single-currency.
- **Denormalized product data.** `name` and `unitPrice` are copied into the cart item.
  On merge, they are overwritten with the latest request values — there is no reference
  to an authoritative catalog.
- **No authentication / authorization.** Anyone can mutate any cart.
- **No soft-delete / audit.** Deletes are physical.
- **No DTO for update responses beyond `CartResponse`.** The service always returns the
  full cart, which may be overkill for large carts.
- **`GlobalExceptionHandler`** catches a generic `Exception` and returns a `500` with
  the exception message — acceptable for a demo, not for production (information leak).
- **Swagger UI is exposed unconditionally.** There is no profile-based toggle; in a
  production deployment you'd typically disable it (or restrict access) via
  `springdoc.api-docs.enabled=false` / `springdoc.swagger-ui.enabled=false`.
- **Trace id scope.** A correlation id (`traceId`) is propagated via MDC for the
  duration of a single HTTP request, but it is not yet propagated to downstream
  calls (e.g. via an outbound `RestClient`/`WebClient` interceptor) because the
  service currently has no outbound dependencies.

---

## 9. Example Scenarios

### Scenario A — Adding items

```
POST /carts                               -> 201  { "id": 1, "items": [], "subtotal": 0.00 }
POST /carts/1/items
     { "productId": "SKU-1", "name": "Book",  "unitPrice": 19.90, "quantity": 1 }
                                          -> 201  subtotal: 19.90
POST /carts/1/items
     { "productId": "SKU-2", "name": "Pen",   "unitPrice":  2.50, "quantity": 4 }
                                          -> 201  subtotal: 29.90
POST /carts/1/items
     { "productId": "SKU-1", "name": "Book",  "unitPrice": 19.90, "quantity": 2 }
                                          -> 201  items: [ Book x3, Pen x4 ], subtotal: 69.70
```

### Scenario B — Updating quantity

```
PUT /carts/1/items/SKU-2   { "quantity": 1 }   -> 200  Pen x1, subtotal: 62.20
PUT /carts/1/items/SKU-2   { "quantity": 0 }   -> 200  item removed, subtotal: 59.70
PUT /carts/1/items/SKU-9   { "quantity": 1 }   -> 404  item not found
```

### Scenario C — Subtotal precision

Cart with `[(0.10, x3), (3.33, x3), (10.00, x2)]`:

```
GET /carts/1   ->   subtotal: 30.29
```

Computed as `0.30 + 9.99 + 20.00 = 30.29` — exact because `BigDecimal` is used end to end.

---

## 10. Suggestions for Future Improvements

- Add `@Version` optimistic locking on `Cart` for concurrent safety.
- Replace manual validation with `jakarta.validation` (`@NotNull`, `@Positive`, `@Valid`).
- Introduce a `Money` value object (amount + currency) instead of raw `BigDecimal`.
- Add pagination / max-item limits to protect against huge carts.
- Support expiring / abandoned carts (TTL).
- Add authentication (JWT) and ownership checks.
- Publish domain events (`ItemAdded`, `CartCleared`) via Spring `ApplicationEventPublisher` or Kafka.
- Harden OpenAPI exposure per environment (disable or secure in prod).
- Propagate the existing MDC `traceId` to outbound calls (interceptor on `RestClient`/`WebClient`) and integrate with OpenTelemetry for distributed tracing.
- Containerize with Docker and add CI (GitHub Actions) running `mvn verify`.
- Replace H2 with a real DB (Postgres) and add Flyway/Liquibase migrations.

---

## Exercise Hooks

This section lists parts of the system that are **deliberately simple or incomplete**,
so they can be used as the basis for coding exercises. Each hook points at a real file
and describes a plausible extension.

### H1. Add discount logic

- **Where**: `CartService` / `Cart.subtotal()` / new `DiscountService`.
- **Idea**: introduce a `Discount` concept (percentage or fixed amount, per-cart or
  per-item). Compute `total = subtotal - discounts`. Expose a `total` field in
  `CartResponse`. Consider coupon codes.

### H2. Improve validations

- **Where**: `CartService.validateAddRequest` and `GlobalExceptionHandler`.
- **Idea**: switch to `jakarta.validation` annotations on the DTOs (`@NotBlank`,
  `@NotNull`, `@Positive`, `@DecimalMin("0.00")`) and aggregate errors into a structured
  `ValidationErrorResponse` with a list of field errors.

### H3. Handle concurrency

- **Where**: `Cart` entity, `CartService`.
- **Idea**: add `@Version` to `Cart`, catch `OptimisticLockException`, and retry. Write
  a test that simulates two concurrent `addItem` calls and asserts that both quantities
  end up correctly reflected.

### H4. Refactor merge logic

- **Where**: `CartService.addItem`.
- **Idea**: the current implementation refreshes `name`/`unitPrice` on merge. Refactor
  so that price is **authoritatively looked up** from a (fake) `ProductCatalogPort`
  and the request no longer carries price. This isolates the service from clients
  lying about prices.

### H5. Edge cases in quantity handling

- **Where**: `CartService.addItem`, `CartService.updateItemQuantity`.
- **Idea**: add explicit tests and behavior for:
  - `Integer.MAX_VALUE` overflow on merge,
  - adding with `quantity = 0` for a brand-new product (currently rejected — is it right?),
  - decrementing below zero on an existing item (currently removes it — add a test).

### H6. Support multiple currencies

- **Where**: `CartItem`, `CartResponse`.
- **Idea**: add a `currency` field (ISO 4217) and reject adding items with a currency
  different from the cart's current currency.

### H7. Persist and expose a cart `status`

- **Where**: `Cart`.
- **Idea**: add a `CartStatus` enum (`ACTIVE`, `CHECKED_OUT`, `ABANDONED`) and reject
  mutations on non-`ACTIVE` carts.

### H8. Subtotal rounding strategy

- **Where**: `Cart.subtotal()`.
- **Idea**: the rounding mode is hardcoded to `HALF_UP`. Make it configurable via
  `application.yaml` and inject it. Add a test proving that different strategies produce
  different results on a crafted input.
