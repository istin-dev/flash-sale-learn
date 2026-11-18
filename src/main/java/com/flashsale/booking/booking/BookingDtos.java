package com.flashsale.booking.booking;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;

public final class BookingDtos {

    private BookingDtos() {
    }

    public record CreateBookingRequest(
            @NotNull Long seatId,
            @NotBlank @Email String customerEmail) {
    }

    public record BookingResponse(
            Long id,
            Long eventId,
            Long seatId,
            String seatNumber,
            BigDecimal price,
            String customerEmail,
            BookingStatus status,
            Instant createdAt) {

        
                
        public static BookingResponse from(Booking booking) {
            var seat = booking.getSeat();
            return new BookingResponse(
                    booking.getId(),
                    seat.getEvent().getId(),
                    seat.getId(),
                    seat.getSeatNumber(),
                    seat.getPrice(),
                    booking.getCustomerEmail(),
                    booking.getStatus(),
                    booking.getCreatedAt());
        }
    }
}
