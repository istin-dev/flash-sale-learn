# Flash-Sale Ticket Booking

A Spring Boot backend that sells a limited number of seats to thousands of buyers
clicking "Book" at the same second, **without ever selling the same seat twice**.

## Roadmap

| Step | Goal | Status |
|---|---|---|
| 1 | Events, seats, bookings REST API + **prove the double-booking bug** with a concurrency test | ✅ Done |
| 2 | Fix it 3 ways: optimistic lock, pessimistic lock, atomic conditional update | ✅ Done |
| 3 | Redis: seat holds with 5-min expiry, distributed lock; RabbitMQ for confirmations | ⏳ |
| 4 | WebSocket live seat map + simple frontend; JWT security; rate limiting | ⏳ |
| 5 | PostgreSQL + Docker Compose, k6 load test, Prometheus/Grafana, deploy | ⏳ |

## Step 1 result — the bug

`NaiveBookingRaceConditionTest`: 50 buyers try to book **one** seat at the same instant.

```
=== RACE RESULT: 50 buyers -> 10 succeeded, 40 rejected, 10 bookings in DB for ONE seat ===
```

Why: `BookingService.book()` does *check-then-act* — it reads the seat, sees `AVAILABLE`,
then marks it `BOOKED`. Concurrent requests all pass the check before any of them commits.
(It's exactly 10 because the HikariCP connection pool has 10 connections.)

## Step 2 result — the fix (3 ways)

`BookingConcurrencyTest` runs every strategy through two scenarios:

```
50 buyers -> 1 seat      | OPTIMISTIC    |    1 ok |   49 rejected |    1 bookings in DB
50 buyers -> 1 seat      | PESSIMISTIC   |    1 ok |   49 rejected |    1 bookings in DB
50 buyers -> 1 seat      | ATOMIC_UPDATE |    1 ok |   49 rejected |    1 bookings in DB
1000 buyers -> 100 seats | OPTIMISTIC    |  100 ok |  900 rejected |  100 bookings in DB
1000 buyers -> 100 seats | PESSIMISTIC   |  100 ok |  900 rejected |  100 bookings in DB
1000 buyers -> 100 seats | ATOMIC_UPDATE |  100 ok |  900 rejected |  100 bookings in DB
```

| Strategy | How it works | Losers get | Trade-off |
|---|---|---|---|
| `OPTIMISTIC` | `@Version` column → `UPDATE ... WHERE version = ?`; 0 rows = someone beat you | `OptimisticLockingFailureException` → 409 | No waiting; great when conflicts are rare. Under a hot-seat rush most work is wasted. |
| `PESSIMISTIC` | `SELECT ... FOR UPDATE` locks the row first | Wait for the lock, then see `BOOKED` → 409 | Simple to reason about. Buyers queue and hold DB connections while waiting; risk of lock timeouts/deadlocks. |
| `ATOMIC_UPDATE` | `UPDATE seats SET status='BOOKED' WHERE id=? AND status='AVAILABLE'` | 0 rows updated → 409 | One statement, no read-then-write gap, no explicit lock held across app code. **Default.** |

Switch with `booking.strategy=OPTIMISTIC|PESSIMISTIC|ATOMIC_UPDATE` in `application.properties`.

**About timings:** on in-memory H2 on a laptop, run times vary 10× between runs, so they don't rank the
strategies. A real comparison needs PostgreSQL + a load test (Step 5).

**Why not just a unique constraint on `bookings.seat_id`?** Cancellations: a cancelled booking keeps its row,
so the seat could never be sold again. PostgreSQL solves this with a *partial* unique index
(`... WHERE status = 'CONFIRMED'`) — we add it as a last-line safety net in Step 5. H2 doesn't support it.

## Run it

Requires Java 21. No Maven install needed (uses the wrapper).

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
./mvnw test                   # run all tests
```

Then open **http://localhost:8080** — a seat map where you can book/cancel seats, create events,
and run a **flash-sale simulator** that fires hundreds of simultaneous booking requests
(plain HTML/CSS/JS in `src/main/resources/static/`, served by Spring Boot itself).

A demo event with 100 seats is created on startup.
H2 console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:tickets`, user `sa`).

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/events` | Create event + seats `{name, venue, startsAt, seatCount, seatPrice}` |
| `GET` | `/api/events` | List events with available seat counts |
| `GET` | `/api/events/{id}` | One event |
| `GET` | `/api/events/{id}/seats?status=AVAILABLE` | Seats (optional status filter) |
| `POST` | `/api/bookings` | Book a seat `{seatId, customerEmail}` → `201`, or `409` if taken |
| `GET` | `/api/bookings/{id}` | One booking |
| `POST` | `/api/bookings/{id}/cancel` | Cancel; seat goes back on sale |
| `GET` | `/actuator/health` | Health check |

Errors use RFC 9457 Problem Details:
```json
{"status":409,"title":"Conflict","detail":"Seat S1 is already booked","instance":"/api/bookings"}
```

## Structure (package by feature)

```
com.flashsale.booking
├── event/     Event entity, repository, service, controller, DTOs
├── seat/      Seat entity + status, repository, service, DTOs
├── booking/   Booking entity, service (the interesting part), controller, DTOs
├── common/    Exceptions + GlobalExceptionHandler (ProblemDetail)
└── config/    DemoDataSeeder
```

## Tech
Java 21 · Spring Boot 4.1 · Spring Web MVC · Spring Data JPA (Hibernate) · Bean Validation · H2 · Actuator · JUnit 5 / AssertJ / MockMvc
