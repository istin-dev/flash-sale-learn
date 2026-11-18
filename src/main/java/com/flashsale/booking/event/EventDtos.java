package com.flashsale.booking.event;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Request/response shapes for the event API.
 * We never return JPA entities directly: DTOs keep the API stable and avoid lazy-loading surprises.
 */
public final class EventDtos {

    private EventDtos() {
    }

    public record CreateEventRequest(
            @NotBlank String name,
            @NotBlank String venue,
            @NotNull @Future LocalDateTime startsAt,
            @Min(1) @Max(10_000) int seatCount,
            @NotNull @DecimalMin("0.0") BigDecimal seatPrice) {
    }

    public record EventResponse(
            Long id,
            String name,
            String venue,
            LocalDateTime startsAt,
            long totalSeats,
            long availableSeats) {
    }
}
