package com.flashsale.booking.seat;

import com.flashsale.booking.event.Event;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.math.BigDecimal;

@Entity
@Table(name = "seats",
        uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "seat_number"}))
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id")
    private Event event;

    @Column(name = "seat_number", nullable = false)
    private String seatNumber;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SeatStatus status = SeatStatus.AVAILABLE;

    /**
     * Optimistic-lock counter. Hibernate turns every update into
     *   UPDATE seats SET ..., version = 6 WHERE id = ? AND version = 5
     * If another transaction already changed the row, 0 rows match and Hibernate
     * throws an OptimisticLockException instead of silently overwriting.
     */
    @Version
    private Long version;

    protected Seat() {
        // required by JPA
    }

    public Seat(Event event, String seatNumber, BigDecimal price) {
        this.event = event;
        this.seatNumber = seatNumber;
        this.price = price;
    }

    public boolean isAvailable() {
        return status == SeatStatus.AVAILABLE;
    }

    public void markBooked() {
        this.status = SeatStatus.BOOKED;
    }

    public void release() {
        this.status = SeatStatus.AVAILABLE;
    }

    public Long getId() { return id; }
    public Event getEvent() { return event; }
    public String getSeatNumber() { return seatNumber; }
    public BigDecimal getPrice() { return price; }
    public SeatStatus getStatus() { return status; }
}
