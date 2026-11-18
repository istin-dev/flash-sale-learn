package com.flashsale.booking.seat;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/** Spring Data generates the SQL for derived methods from their names. */
public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByEventIdOrderById(Long eventId);

    List<Seat> findByEventIdAndStatusOrderById(Long eventId, SeatStatus status);

    long countByEventId(Long eventId);

    long countByEventIdAndStatus(Long eventId, SeatStatus status);

    /**
     * PESSIMISTIC strategy: SELECT ... FOR UPDATE.
     * The row stays locked until our transaction ends, so other buyers WAIT here
     * and then read the up-to-date status (BOOKED).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Seat s where s.id = :id")
    Optional<Seat> findByIdForUpdate(@Param("id") Long id);

    /**
     * ATOMIC strategy: check and book in ONE statement.
     *   UPDATE seats SET status='BOOKED' WHERE id=? AND status='AVAILABLE'
     * Returns 1 if we got the seat, 0 if someone else already did.
     * (We bump version too, so it plays nicely with optimistic locking.)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Seat s
               set s.status = :booked, s.version = s.version + 1
             where s.id = :id and s.status = :available
            """)
    int markBookedIfAvailable(@Param("id") Long id,
                              @Param("available") SeatStatus available,
                              @Param("booked") SeatStatus booked);
}
