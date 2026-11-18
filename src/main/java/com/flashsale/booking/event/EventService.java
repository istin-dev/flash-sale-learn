package com.flashsale.booking.event;

import com.flashsale.booking.common.NotFoundException;
import com.flashsale.booking.event.EventDtos.CreateEventRequest;
import com.flashsale.booking.event.EventDtos.EventResponse;
import com.flashsale.booking.seat.Seat;
import com.flashsale.booking.seat.SeatRepository;
import com.flashsale.booking.seat.SeatStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class EventService {

    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;

    public EventService(EventRepository eventRepository, SeatRepository seatRepository) {
        this.eventRepository = eventRepository;
        this.seatRepository = seatRepository;
    }

    /** Creates the event and all of its seats (S1, S2, ... Sn) in one transaction. */
    @Transactional
    public EventResponse create(CreateEventRequest request) {
        Event event = eventRepository.save(new Event(request.name(), request.venue(), request.startsAt()));

        List<Seat> seats = new ArrayList<>(request.seatCount());
        for (int i = 1; i <= request.seatCount(); i++) {
            seats.add(new Seat(event, "S" + i, request.seatPrice()));
        }
        seatRepository.saveAll(seats);

        return toResponse(event);
    }

    @Transactional(readOnly = true)
    public List<EventResponse> findAll() {
        return eventRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public EventResponse findById(Long id) {
        return toResponse(getEvent(id));
    }

    @Transactional(readOnly = true)
    public Event getEvent(Long id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Event " + id + " not found"));
    }

    private EventResponse toResponse(Event event) {
        long total = seatRepository.countByEventId(event.getId());
        long available = seatRepository.countByEventIdAndStatus(event.getId(), SeatStatus.AVAILABLE);
        return new EventResponse(event.getId(), event.getName(), event.getVenue(), event.getStartsAt(), total, available);
    }
}
