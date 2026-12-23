package com.quickcharge.booking;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(
            @Valid @RequestBody BookingService.CreateBookingRequest req,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.createBooking(req, idempotencyKey));
    }

    @GetMapping
    public List<Map<String, Object>> list(@RequestParam(required = false) String status) {
        return bookingService.listMyBookings(status);
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable UUID id) {
        return bookingService.getBookingDetail(id);
    }

    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable UUID id,
                                      @RequestBody(required = false) BookingService.CancelBookingRequest req) {
        return bookingService.cancelBooking(id, req);
    }

    @PostMapping("/{id}/reschedule")
    public Map<String, Object> reschedule(@PathVariable UUID id,
                                          @Valid @RequestBody BookingService.RescheduleRequest req) {
        return bookingService.rescheduleBooking(id, req);
    }

    @PostMapping("/{id}/check-in")
    public Map<String, Object> checkIn(@PathVariable UUID id,
                                       @RequestBody(required = false) BookingService.CheckInRequest req) {
        return bookingService.checkIn(id, req);
    }
}
