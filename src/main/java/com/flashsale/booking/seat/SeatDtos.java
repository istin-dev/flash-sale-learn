package com.flashsale.booking.seat;

import java.math.BigDecimal;

public final class SeatDtos {

    private SeatDtos() {
    }

    public record SeatResponse(Long id, String seatNumber, BigDecimal price, SeatStatus status) {

        public static SeatResponse from(Seat seat) {
            return new SeatResponse(seat.getId(), seat.getSeatNumber(), seat.getPrice(), seat.getStatus());
        }
    }
}
