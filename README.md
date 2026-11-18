# Flash-Sale Ticket Booking

A Spring Boot backend that sells a limited number of seats to thousands of buyers
clicking "Book" at the same second, **without ever selling the same seat twice**.

## Roadmap

| Step | Goal | Status |
|---|---|---|
| 1 | Events, seats, bookings REST API + **prove the double-booking bug** with a concurrency test | ✅ Done |
| 2 | Fix it: DB constraint, optimistic locking, pessimistic locking — compare them | ⏳ |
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

## Run it

Requires Java 21. No Maven install needed (uses the wrapper).

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
./mvnw test                   # run all tests
```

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
