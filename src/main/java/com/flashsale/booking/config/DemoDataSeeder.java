package com.flashsale.booking.config;

import com.flashsale.booking.event.EventDtos.CreateEventRequest;
import com.flashsale.booking.event.EventRepository;
import com.flashsale.booking.event.EventService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Creates one demo event with 100 seats on startup so the API has data to play with. */
@Component
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final EventRepository eventRepository;
    private final EventService eventService;

    public DemoDataSeeder(EventRepository eventRepository, EventService eventService) {
        this.eventRepository = eventRepository;
        this.eventService = eventService;
    }

    @Override
    public void run(String... args) {
        if (eventRepository.count() > 0) {
            return;
        }
        var event = eventService.create(new CreateEventRequest(
                "Demo Flash Sale Concert",
                "City Arena",
                LocalDateTime.now().plusDays(30),
                100,
                new BigDecimal("49.99")));
        log.info("Seeded demo event id={} with {} seats", event.id(), event.totalSeats());
    }
}
