package com.flashsale.booking.seat;

import com.flashsale.booking.common.NotFoundException;
import com.flashsale.booking.event.EventRepository;
import com.flashsale.booking.seat.SeatDtos.SeatResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SeatService {

    private final SeatRepository seatRepository;
    private final EventRepository eventRepository;

    public SeatService(SeatRepository seatRepository, EventRepository eventRepository) {
        this.seatRepository = seatRepository;
        this.eventRepository = eventRepository;
    }

    @Transactional(readOnly = true)
    public List<SeatResponse> findByEvent(Long eventId, SeatStatus status) {
        if (!eventRepository.existsById(eventId)) {
            throw new NotFoundException("Event " + eventId + " not found");
        }
        List<Seat> seats = (status == null)
                ? seatRepository.findByEventIdOrderById(eventId)
                : seatRepository.findByEventIdAndStatusOrderById(eventId, status);
        return seats.stream().map(SeatResponse::from).toList();
    }
}
