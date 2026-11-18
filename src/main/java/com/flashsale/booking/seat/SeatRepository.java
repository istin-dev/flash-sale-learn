package com.flashsale.booking.seat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data generates the SQL for these methods from their names. */
public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByEventIdOrderById(Long eventId);

    List<Seat> findByEventIdAndStatusOrderById(Long eventId, SeatStatus status);

    long countByEventId(Long eventId);

    long countByEventIdAndStatus(Long eventId, SeatStatus status);
}
