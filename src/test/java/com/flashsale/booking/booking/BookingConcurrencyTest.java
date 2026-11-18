package com.flashsale.booking.booking;

import com.flashsale.booking.booking.BookingDtos.CreateBookingRequest;
import com.flashsale.booking.common.ConflictException;
import com.flashsale.booking.event.EventDtos.CreateEventRequest;
import com.flashsale.booking.event.EventService;
import com.flashsale.booking.seat.Seat;
import com.flashsale.booking.seat.SeatRepository;
import com.flashsale.booking.seat.SeatStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * STEP 2 — proves the fix, for every strategy.
 *
 * Step 1 result (naive check-then-act): 50 buyers on 1 seat → 10 bookings. 💥
 * Expected now: never more than one confirmed booking per seat.
 */
@SpringBootTest
class BookingConcurrencyTest {

    @Autowired
    private BookingService bookingService;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private EventService eventService;
    @Autowired
    private SeatRepository seatRepository;

    /** Scenario 1: 50 buyers click the SAME seat at the SAME instant. */
    @ParameterizedTest
    @EnumSource(BookingStrategy.class)
    void fiftyBuyersOneSeat_exactlyOneWins(BookingStrategy strategy) throws Exception {
        List<Long> seatIds = createEventWithSeats(1);
        Long seatId = seatIds.getFirst();

        RaceResult result = race(50, 50, i -> seatId, strategy);

        long bookingsInDb = bookingRepository.countBySeatIdAndStatus(seatId, BookingStatus.CONFIRMED);
        result.print("50 buyers -> 1 seat", strategy, bookingsInDb);

        assertThat(result.unexpectedErrors).as("unexpected errors").isEmpty();
        assertThat(bookingsInDb).isEqualTo(1);
        assertThat(result.succeeded.get()).isEqualTo(1);
        assertThat(result.rejected.get()).isEqualTo(49);
    }

    /** Scenario 2: a realistic flash sale — 1000 buyers fight over 100 seats. */
    @ParameterizedTest
    @EnumSource(BookingStrategy.class)
    void flashSale_1000BuyersOn100Seats_neverOversells(BookingStrategy strategy) throws Exception {
        List<Long> seatIds = createEventWithSeats(100);
        Random random = new Random(42); // fixed seed = same "crowd" for every strategy
        List<Long> choices = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            choices.add(seatIds.get(random.nextInt(seatIds.size())));
        }

        RaceResult result = race(1000, 64, choices::get, strategy);

        long totalBookings = 0;
        long bookedSeats = 0;
        for (Long seatId : seatIds) {
            long n = bookingRepository.countBySeatIdAndStatus(seatId, BookingStatus.CONFIRMED);
            assertThat(n).as("bookings for seat %d", seatId).isLessThanOrEqualTo(1);
            totalBookings += n;
            Seat seat = seatRepository.findById(seatId).orElseThrow();
            if (seat.getStatus() == SeatStatus.BOOKED) {
                bookedSeats++;
            }
        }
        result.print("1000 buyers -> 100 seats", strategy, totalBookings);

        assertThat(result.unexpectedErrors).as("unexpected errors").isEmpty();
        assertThat(result.succeeded.get()).isEqualTo((int) totalBookings);
        assertThat(bookedSeats).as("every BOOKED seat has exactly one booking").isEqualTo(totalBookings);
        long distinctSeatsRequested = choices.stream().distinct().count();
        assertThat(totalBookings).as("every requested seat got sold").isEqualTo(distinctSeatsRequested);
    }

    // ---------------------------------------------------------------- helpers

    private List<Long> createEventWithSeats(int seats) {
        var event = eventService.create(new CreateEventRequest(
                "Race Test", "Test Hall", LocalDateTime.now().plusDays(1), seats, BigDecimal.TEN));
        return seatRepository.findByEventIdOrderById(event.id()).stream().map(Seat::getId).toList();
    }

    /** Fires {@code buyers} booking attempts from {@code threads} threads, all released at once. */
    private RaceResult race(int buyers, int threads, java.util.function.IntFunction<Long> seatForBuyer,
                            BookingStrategy strategy) throws Exception {
        RaceResult result = new RaceResult();
        CountDownLatch startGun = new CountDownLatch(1);
        long start;

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < buyers; i++) {
                Long seatId = seatForBuyer.apply(i);
                String email = "buyer" + i + "@test.com";
                futures.add(pool.submit(() -> {
                    startGun.await();
                    try {
                        bookingService.book(new CreateBookingRequest(seatId, email), strategy);
                        result.succeeded.incrementAndGet();
                    } catch (ConflictException | OptimisticLockingFailureException
                             | PessimisticLockingFailureException expected) {
                        result.rejected.incrementAndGet();
                    } catch (Exception e) {
                        result.unexpectedErrors.merge(e.getClass().getSimpleName(), 1, Integer::sum);
                    }
                    return null;
                }));
            }
            start = System.nanoTime();
            startGun.countDown();
            for (Future<?> f : futures) {
                f.get(60, TimeUnit.SECONDS);
            }
        }
        result.elapsedMs = (System.nanoTime() - start) / 1_000_000;
        return result;
    }

    private static final class RaceResult {
        final AtomicInteger succeeded = new AtomicInteger();
        final AtomicInteger rejected = new AtomicInteger();
        final Map<String, Integer> unexpectedErrors = new ConcurrentHashMap<>();
        long elapsedMs;

        void print(String scenario, BookingStrategy strategy, long bookingsInDb) {
            System.out.printf("%n=== %-24s | %-13s | %4d ok | %4d rejected | %4d bookings in DB | %5d ms | errors=%s ===%n%n",
                    scenario, strategy, succeeded.get(), rejected.get(), bookingsInDb, elapsedMs, unexpectedErrors);
        }
    }
}
