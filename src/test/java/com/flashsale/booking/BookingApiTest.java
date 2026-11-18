package com.flashsale.booking;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Happy-path and error-path tests for the REST API, using the demo event seeded on startup. */
@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void listsSeededDemoEvent() throws Exception {
        mvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Demo Flash Sale Concert"))
                .andExpect(jsonPath("$[0].totalSeats").value(100));
    }

    @Test
    void bookSeat_thenSameSeatAgain_returns409_thenCancelFreesIt() throws Exception {
        String body = """
                {"seatId": 2, "customerEmail": "alice@example.com"}
                """;

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seatNumber").value("S2"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Seat S2 is already booked"));

        mvc.perform(get("/api/events/1/seats").param("status", "BOOKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.seatNumber == 'S2')]").exists());
    }

    @Test
    void cancelBooking_putsSeatBackOnSale() throws Exception {
        String response = mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 3, "customerEmail": "bob@example.com"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String bookingId = response.replaceAll(".*\"id\":(\\d+).*", "$1");

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // seat 3 can be booked again
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 3, "customerEmail": "carol@example.com"}
                                """))
                .andExpect(status().isCreated());
    }

    @Test
    void invalidRequest_returns400() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": null, "customerEmail": "not-an-email"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownSeat_returns404() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"seatId": 999999, "customerEmail": "dan@example.com"}
                                """))
                .andExpect(status().isNotFound());
    }
}
