package com.flashsale.booking.common;

/** Thrown when a request clashes with the current state (e.g. seat already booked). Mapped to HTTP 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
