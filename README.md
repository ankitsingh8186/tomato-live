# Tomato Live — order dispatch and live tracking backend

A single-deployable Java 17 / Spring Boot backend for food ordering, payment confirmation, rider dispatch, and live tracking. The HTTP API does not perform dispatch synchronously: `READY` orders are published after commit to RabbitMQ and processed by a worker.

## Stack

- Java 17, Spring Boot 3.5.x, Maven
- PostgreSQL for durable orders, offers, assignments, payments, and idempotency records
- Redis GEO + short-lived rider metadata for location ingestion and offline detection
- RabbitMQ for asynchronous dispatch jobs
- JWT + Spring Security for CUSTOMER, RESTAURANT, RIDER, and ADMIN roles
- Server-Sent Events (SSE) for order tracking
- Springdoc OpenAPI at `/docs`

## Run locally

The easiest path is Docker Compose (Docker and Docker Compose must be installed):

```bash
git clone <your-public-repository-url>
cd tomato-live
docker compose up --build
```

The API is at `http://localhost:8080`; Swagger UI is at `http://localhost:8080/docs`. RabbitMQ management is at `http://localhost:15672` (default local credentials: `guest` / `guest`).

For development without the API container, start PostgreSQL, Redis, and RabbitMQ using the first three services in `docker-compose.yml`, then run:

```bash
mvn spring-boot:run
```

Copy `.env.example` to `.env` and export the variables into the shell before running Maven. Never use the example JWT secret or evaluation settings in production.

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/tomato` | PostgreSQL JDBC URL |
| `DATABASE_USER` / `DATABASE_PASSWORD` | `tomato` / `tomato` | Database credentials |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis connection |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` | `localhost` / `5672` | RabbitMQ connection |
| `JWT_SECRET` | development placeholder | HMAC secret, at least 32 bytes |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | unset | Optional first-run admin account; password must be at least 12 characters |
| `EVAL_ENABLED` | `false` | Enables the automated-evaluation actor hook |
| `WEBHOOK_SECRET` | `whsec_aiopen_r2_test` | Payment webhook HMAC secret |
| `WEBHOOK_TOLERANCE_SECONDS` | `300` | Maximum accepted signature age |
| `DISPATCH_RADIUS_KM` | `5` | Rider search radius |
| `OFFER_TIMEOUT_SECONDS` | `30` | Rider offer timeout |
| `RIDER_SILENT_SECONDS` | `60` | Offline threshold |
| `OPENAI_API_KEY` | unset | Optional LLM wording layer for support answers |
| `OPENAI_MODEL` | `gpt-4.1-mini` | Optional support model |

For the required test environment set `EVAL_ENABLED=true` and `WEBHOOK_SECRET=whsec_aiopen_r2_test`.

## API contract

All protected endpoints require `Authorization: Bearer <JWT>`. JSON errors have one shape:

```json
{
  "timestamp": "2026-12-26T10:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Illegal order transition",
  "path": "/api/orders/.../status"
}
```

### Authentication

`POST /api/auth/register`

```json
{
  "name": "Example Customer",
  "email": "customer@example.com",
  "password": "a-strong-password",
  "role": "CUSTOMER"
}
```

Rider registration can include `"role":"RIDER","capacity":2`; restaurant registration can include `"role":"RESTAURANT","lat":30.9,"lng":75.85`. Registration returns `{ "userId", "role", "token" }`. Set `ADMIN_EMAIL` and an `ADMIN_PASSWORD` of at least 12 characters to bootstrap an ADMIN login at startup; admin self-registration is intentionally blocked.

`POST /api/auth/login` accepts `{ "email", "password" }`.

### Evaluation actor hook — exact path and response fields

`POST /api/eval/actors` is available only when `EVAL_ENABLED=true`.

```json
{
  "riders": 100,
  "restaurants": 1,
  "customers": 200,
  "near": { "lat": 30.901, "lng": 75.8573 },
  "rider_capacity": 2
}
```

Response shape:

```json
{
  "riders": [{ "id": "...", "token": "...", "capacity": 2 }],
  "restaurants": [{ "id": "...", "token": "..." }],
  "customers": [{ "id": "...", "token": "..." }]
}
```

The `id` is also the actor's user ID. Evaluation-created riders are seeded into Redis GEO at nearby offsets; restaurant profiles use the `near` coordinate.

### Create order and pay

`POST /api/orders` — CUSTOMER JWT plus a required `Idempotency-Key` header.

```json
{
  "restaurantId": "<restaurant-id>",
  "total": 249.00,
  "deliveryLat": 30.905,
  "deliveryLng": 75.862
}
```

The order is created as `PLACED` and payment as `PENDING`. Repeating the same key and body returns the original order; reusing that key with a different payload returns `409 Conflict`.

The mock provider calls `POST /api/payments/webhook` without JWT. It must send the exact raw JSON body and this header:

`X-Signature: t=<unix-seconds>,v1=<hex-hmac-sha256>`

The signed message is `<t>.<raw body>` and the key is `WEBHOOK_SECRET`. The endpoint uses constant-time signature comparison, timestamp tolerance, amount matching, and unique event IDs. Replayed event IDs and payments already marked successful are rejected with `409`.

Example signature generation:

```python
import hashlib, hmac, json, time
body = json.dumps({"id":"evt_123","type":"payment.succeeded",
                   "data":{"order_id":"<order-id>","amount":249.00}}, separators=(",", ":"))
t = str(int(time.time()))
v1 = hmac.new(b"whsec_aiopen_r2_test", f"{t}.{body}".encode(), hashlib.sha256).hexdigest()
header = f"t={t},v1={v1}"
```

After payment succeeds, the restaurant changes the order to `ACCEPTED`, then `READY` using `POST /api/orders/{id}/status` with `{ "status": "ACCEPTED" }` and `{ "status": "READY" }` respectively. An unpaid order cannot be accepted.

### Rider location, offers, and acceptance

- `POST /api/riders/{id}/location` — RIDER JWT, `{ "lat": 30.901, "lng": 75.857 }`; the rider can update only their own ID.
- `GET /api/riders/{id}/offers` — returns `{ "offers": [{ "offer_id": "...", "order_id": "..." }] }`.
- `POST /api/riders/{id}/offers/{offerId}/accept` — RIDER JWT; returns `204` on acceptance.

Location pings update Redis GEO and a metadata hash with a 65-second TTL. A rider is considered online only when the latest ping is no older than 60 seconds. The database is not written on every location ping.

### Order status and tracking

- `GET /api/orders/{id}` returns at least `id`, `status`, and `total` (also payment status and rider metadata).
- `POST /api/orders/{id}/status` accepts `{ "status": "...", "reason": "optional" }`.
- `GET /api/orders/{id}/track` returns an SSE stream. Events include `snapshot`, `order_status`, `rider_assigned`, and `rider_location`.

Use browser `EventSource` or an SSE client with a bearer-token capable HTTP client. Native browser `EventSource` does not support custom Authorization headers; production clients should use a fetch-based SSE client or a short-lived signed tracking token.

### AI support / operational delay classification

`POST /api/support/ask` — CUSTOMER or ADMIN JWT:

```json
{ "order_id": "<order-id>", "question": "Where is my order?" }
```

The support service calls explicit data tools (`lookup_order`, `classify_delay`, and `lookup_assigned_rider_location`) and only responds with facts returned from the database/Redis. Delay categories use operational thresholds: restaurant confirmation 5 minutes, preparation 20 minutes, dispatch supply 5 minutes, rider travel 30 minutes. The response includes `toolsCalled` and `dataAsOf`. The support endpoint always invokes its database/Redis tools first and remains fully usable without an LLM key. When `OPENAI_API_KEY` is configured, an optional LLM phrases the verified tool output; its response is rejected if it omits the exact database status token or names a conflicting status.

## Dispatch correctness and concurrency

1. The restaurant's `READY` status is committed before a `OrderReadyEvent` is observed. The transaction listener then publishes the order ID to RabbitMQ.
2. The worker locks the order row (`SELECT ... FOR UPDATE`) and exits if the order is no longer READY, already assigned, or already has a pending offer.
3. Redis GEO returns online riders inside the configured radius. Candidates previously offered this order are skipped.
4. The worker locks the candidate rider row before checking `activeLoad < capacity`. It increments `activeLoad` and inserts the PENDING offer in the same database transaction. Because all concurrent dispatches for a rider serialize on that row lock, the reservation cannot exceed capacity.
5. A rider can accept only a PENDING, unexpired offer. Acceptance locks the offer and order, checks that no assignment exists, and inserts a row with a unique constraint on `order_id`. A late accept returns `409`; it never revives the offer.
6. A scheduler expires pending offers, releases their capacity reservation, and queues the next dispatch attempt. A recovery scheduler also requeues READY orders that currently have no pending offer or assignment.
7. Capacity includes pending-offer reservations and active assignments. Delivery or permitted cancellation releases a slot.

The unique `rider_assignments.order_id` constraint is the final database-level guard against two assignments for one order. The worker is intentionally queue-driven, not called from the order-status HTTP request.

## Tests and simulator

Run unit tests:

```bash
mvn test
```

The test suite covers the legal order transition graph and payment webhook signature validation (valid, tampered, and stale payloads).

Run the optional 200-order / 100-rider simulation against a running stack:

```bash
pip install -r requirements.txt
python scripts/simulate.py
```

Override `BASE_URL`, `ORDER_COUNT`, `RIDER_COUNT`, `BASE_LAT`, `BASE_LNG`, and `WEBHOOK_SECRET` as needed. Rider agents continuously ping locations and poll/accept their offers while concurrent clients create and ready orders.

## Known operational notes

- This is a single application deployment with modular packages; PostgreSQL, Redis, and RabbitMQ are infrastructure dependencies.
- Database schema uses Hibernate `ddl-auto=update` for this take-home. For production, replace it with versioned Flyway migrations.
- SSE subscriptions are held in the app process. For multiple API replicas, use Redis Pub/Sub (or another shared event bus) to fan out tracking events to the correct replica.
- ETA is a transparent straight-line distance estimate using a 20 km/h city average plus a 2-minute buffer, not a road-network routing estimate. When delivery coordinates are not supplied, the API reports ETA as unavailable.
- Evaluation actor creation is intentionally disabled by default and should remain disabled outside the test deployment.
- No repository can be published to GitHub without access to the user's GitHub account. Create the public repository after the assignment unlocks, then run the Git commands below.

## Publish to a public GitHub repository

```bash
git init
git add .
git commit -m "Build Tomato Live backend"
git branch -M main
git remote add origin https://github.com/<your-username>/tomato-live.git
git push -u origin main
```

Create the GitHub repository as **Public** and leave the “Initialize this repository” options unchecked before pushing.
