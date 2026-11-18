package com.flashsale.booking.booking;

import com.flashsale.booking.booking.BookingDtos.BookingResponse;
import com.flashsale.booking.booking.BookingDtos.CreateBookingRequest;
import com.flashsale.booking.common.ConflictException;
import com.flashsale.booking.common.NotFoundException;
import com.flashsale.booking.seat.Seat;
import com.flashsale.booking.seat.SeatRepository;
import com.flashsale.booking.seat.SeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * STEP 2 — the double-booking bug from Step 1 is fixed three different ways.
 *
 * Step 1 did "check-then-act" with no protection: read seat → if AVAILABLE → mark BOOKED.
 * Ten concurrent buyers all passed the check before anyone committed → 10 bookings, 1 seat.
 * (See git commit "Step 1" for the broken version.)
 */
@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final SeatRepository seatRepository;
    private final BookingStrategy defaultStrategy;

    public BookingService(BookingRepository bookingRepository,
                          SeatRepository seatRepository,
                          @Value("${booking.strategy:ATOMIC_UPDATE}") BookingStrategy defaultStrategy) {
        this.bookingRepository = bookingRepository;
        this.seatRepository = seatRepository;
        this.defaultStrategy = defaultStrategy;
    }

    /** Used by the REST API: books with the strategy configured in application.properties. */
    @Transactional
    public BookingResponse book(CreateBookingRequest request) {
        return book(request, defaultStrategy);
    }

    /** Used by tests to compare strategies. */
    @Transactional
    public BookingResponse book(CreateBookingRequest request, BookingStrategy strategy) {
        Seat seat = switch (strategy) {
            case OPTIMISTIC -> reserveOptimistic(request.seatId());
            case PESSIMISTIC -> reservePessimistic(request.seatId());
            case ATOMIC_UPDATE -> reserveAtomic(request.seatId());
        };
        Booking booking = bookingRepository.save(new Booking(seat, request.customerEmail()));
        return BookingResponse.from(booking);
    }

    /**
     * 1) OPTIMISTIC — "hope nobody else touches it, but verify on write".
     * Everyone reads version=0 and passes the check. The first UPDATE ... WHERE version=0
     * wins; the others match 0 rows → ObjectOptimisticLockingFailureException → 409.
     * We flush right away so the conflict is detected HERE, before inserting a booking.
     */
    private Seat reserveOptimistic(Long seatId) {
        Seat seat = seatRepository.findById(seatId).orElseThrow(() -> seatNotFound(seatId));
        ensureAvailable(seat);
        seat.markBooked();
        return seatRepository.saveAndFlush(seat);
    }

    /**
     * 2) PESSIMISTIC — "lock it first, then look".
     * SELECT ... FOR UPDATE makes other buyers wait on the row lock. When it's their turn
     * they read the committed status (BOOKED) and get a normal 409.
     */
    private Seat reservePessimistic(Long seatId) {
        Seat seat = seatRepository.findByIdForUpdate(seatId).orElseThrow(() -> seatNotFound(seatId));
        ensureAvailable(seat);
        seat.markBooked();
        return seat;
    }

    /**
     * 3) ATOMIC UPDATE — "let the database do check + act in one step".
     * No read before the write, so there is no gap for another buyer to sneak into.
     */
    private Seat reserveAtomic(Long seatId) {
        int updated = seatRepository.markBookedIfAvailable(seatId, SeatStatus.AVAILABLE, SeatStatus.BOOKED);
        Seat seat = seatRepository.findById(seatId).orElseThrow(() -> seatNotFound(seatId));
        if (updated == 0) {
            throw alreadyBooked(seat);
        }
        return seat;
    }

    @Transactional(readOnly = true)
    public BookingResponse findById(Long id) {
        return BookingResponse.from(getBooking(id));
    }

    /** Cancels the booking and puts the seat back on sale. */
    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = getBooking(id);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new ConflictException("Booking " + id + " is already cancelled");
        }
        booking.cancel();
        booking.getSeat().release();
        return BookingResponse.from(booking);
    }

    private Booking getBooking(Long id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    private static void ensureAvailable(Seat seat) {
        if (!seat.isAvailable()) {
            throw alreadyBooked(seat);
        }
    }

    private static ConflictException alreadyBooked(Seat seat) {
        return new ConflictException("Seat " + seat.getSeatNumber() + " is already booked");
    }

    private static NotFoundException seatNotFound(Long seatId) {
        return new NotFoundException("Seat " + seatId + " not found");
    }
}
