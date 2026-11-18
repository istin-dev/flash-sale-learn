package com.flashsale.booking.booking;

import com.flashsale.booking.booking.BookingDtos.BookingResponse;
import com.flashsale.booking.booking.BookingDtos.CreateBookingRequest;
import com.flashsale.booking.common.ConflictException;
import com.flashsale.booking.common.NotFoundException;
import com.flashsale.booking.seat.Seat;
import com.flashsale.booking.seat.SeatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final SeatRepository seatRepository;

    public BookingService(BookingRepository bookingRepository, SeatRepository seatRepository) {
        this.bookingRepository = bookingRepository;
        this.seatRepository = seatRepository;
    }

    /**
     * ⚠️ STEP 1 — DELIBERATELY NAIVE ("check-then-act").
     *
     * This looks correct, and it IS correct when one user clicks at a time.
     * But under a flash-sale rush, many requests run this method at the same moment:
     *
     *   Thread A: reads seat -> AVAILABLE ✔
     *   Thread B: reads seat -> AVAILABLE ✔   (A hasn't committed yet!)
     *   Thread A: marks BOOKED, saves booking, commits
     *   Thread B: marks BOOKED, saves booking, commits   ← same seat sold twice 💥
     *
     * NaiveBookingRaceConditionTest proves this. In Step 2 we fix it.
     */
    @Transactional
    public BookingResponse book(CreateBookingRequest request) {
        Seat seat = seatRepository.findById(request.seatId())
                .orElseThrow(() -> new NotFoundException("Seat " + request.seatId() + " not found"));

        if (!seat.isAvailable()) {                       // 1. CHECK
            throw new ConflictException("Seat " + seat.getSeatNumber() + " is already booked");
        }

        seat.markBooked();                               // 2. ACT
        Booking booking = bookingRepository.save(new Booking(seat, request.customerEmail()));
        return BookingResponse.from(booking);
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
}
