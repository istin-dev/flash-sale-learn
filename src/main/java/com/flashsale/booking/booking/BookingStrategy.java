package com.flashsale.booking.booking;

/**
 * Three ways to stop two buyers getting the same seat.
 * Chosen with the property {@code booking.strategy} (see application.properties).
 */
public enum BookingStrategy {

    /** @Version check on save. No waiting; losers fail fast at write time. */
    OPTIMISTIC,

    /** SELECT ... FOR UPDATE. Buyers queue on the row lock, one at a time. */
    PESSIMISTIC,

    /** UPDATE ... WHERE status = 'AVAILABLE'. Check + book in a single SQL statement. */
    ATOMIC_UPDATE
}
