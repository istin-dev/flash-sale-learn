package com.flashsale.booking.event;

import com.flashsale.booking.event.EventDtos.CreateEventRequest;
import com.flashsale.booking.event.EventDtos.EventResponse;
import com.flashsale.booking.seat.SeatDtos.SeatResponse;
import com.flashsale.booking.seat.SeatService;
import com.flashsale.booking.seat.SeatStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;
    private final SeatService seatService;

    public EventController(EventService eventService, SeatService seatService) {
        this.eventService = eventService;
        this.seatService = seatService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EventResponse create(@Valid @RequestBody CreateEventRequest request) {
        return eventService.create(request);
    }

    @GetMapping
    public List<EventResponse> findAll() {
        return eventService.findAll();
    }

    @GetMapping("/{id}")
    public EventResponse findById(@PathVariable Long id) {
        return eventService.findById(id);
    }

    /** GET /api/events/1/seats?status=AVAILABLE */
    @GetMapping("/{id}/seats")
    public List<SeatResponse> seats(@PathVariable Long id,
                                    @RequestParam(required = false) SeatStatus status) {
        return seatService.findByEvent(id, status);
    }
}
