
package com.pearlnails.backend.appointment;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import com.pearlnails.backend.appointment.dto.AvailableTimeSlotResponse;

@RestController
@RequestMapping("/api/availability")
public class AvailabilityController {

    private final AppointmentSlotService slotService;

    public AvailabilityController(
        AppointmentSlotService slotService
    ) {
        this.slotService = slotService;
    }

    @GetMapping
    public List<AvailableTimeSlotResponse> getAvailableSlots(
        @RequestParam Long employeeId,
        @RequestParam Long serviceId,
        @RequestParam
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate date
    ) {
        return slotService.getAvailableSlots(
            employeeId,
            serviceId,
            date
        );
    }
}
