package com.flashsale.booking.booking;

import com.flashsale.booking.booking.BookingDtos.CreateBookingRequest;
import com.flashsale.booking.event.EventDtos.CreateEventRequest;
import com.flashsale.booking.event.EventService;
import com.flashsale.booking.seat.SeatRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * STEP 1 — proves the bug.
 *
 * 50 buyers click "Book" on the SAME seat at the SAME instant.
 * Correct behaviour: exactly 1 booking succeeds, 49 get "already booked".
 * Naive behaviour:   several bookings succeed → the seat is oversold.
 *
 * This test currently asserts the BUG exists (more than 1 booking).
 * In Step 2 we fix BookingService and flip this assertion to isEqualTo(1).
 */
@SpringBootTest
class NaiveBookingRaceConditionTest {

    private static final int BUYERS = 50;

    @Autowired
    private BookingService bookingService;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private EventService eventService;
    @Autowired
    private SeatRepository seatRepository;

    @Test
    void manyBuyersOnOneSeat_naiveCodeSellsTheSameSeatMoreThanOnce() throws Exception {
        // An event with exactly ONE seat
        var event = eventService.create(new CreateEventRequest(
                "Race Test", "Test Hall", LocalDateTime.now().plusDays(1), 1, BigDecimal.TEN));
        Long seatId = seatRepository.findByEventIdOrderById(event.id()).getFirst().getId();

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        CountDownLatch startGun = new CountDownLatch(1);

        try (ExecutorService pool = Executors.newFixedThreadPool(BUYERS)) {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < BUYERS; i++) {
                String email = "buyer" + i + "@test.com";
                futures.add(pool.submit(() -> {
                    startGun.await();                       // everyone waits here...
                    try {
                        bookingService.book(new CreateBookingRequest(seatId, email));
                        succeeded.incrementAndGet();
                    } catch (Exception e) {
                        rejected.incrementAndGet();
                    }
                    return null;
                }));
            }
            startGun.countDown();                           // ...then all go at once
            for (Future<?> f : futures) {
                f.get(30, TimeUnit.SECONDS);
            }
        }

        long bookingsInDb = bookingRepository.countBySeatIdAndStatus(seatId, BookingStatus.CONFIRMED);
        System.out.printf("%n=== RACE RESULT: %d buyers -> %d succeeded, %d rejected, %d bookings in DB for ONE seat ===%n%n",
                BUYERS, succeeded.get(), rejected.get(), bookingsInDb);

        // 💥 The bug: one seat, many confirmed bookings.
        assertThat(bookingsInDb)
                .as("naive check-then-act should oversell under concurrency")
                .isGreaterThan(1);
    }
}
