package com.flashsale.booking.booking;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    long countBySeatIdAndStatus(Long seatId, BookingStatus status);
}
