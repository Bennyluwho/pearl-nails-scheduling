package com.pearlnails.backend.appointment;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

import com.pearlnails.backend.appointment.dto.AppointmentResponse;
import com.pearlnails.backend.appointment.dto.CreateAppointmentRequest;
import com.pearlnails.backend.appointment.dto.UpdateAppointmentStatusRequest;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    
    private final AppointmentService appointmentService;
    private final AppointmentManagementService managementService;

    public AppointmentController(
        AppointmentService appointmentService,
        AppointmentManagementService managementService
    ) {
        this.appointmentService = appointmentService;
        this.managementService = managementService;
    }

    // CREATE: Book an appointment.

    @PostMapping 
    public ResponseEntity<AppointmentResponse> createAppointment(
        @Valid @RequestBody CreateAppointmentRequest request
    ) {
        AppointmentResponse created =
            appointmentService.createAppointment(request);
        
        URI location = URI.create(
            "/api/appointments/" + created.id()
        );

        return ResponseEntity
            .created(location)
            .body(created);
    }

    // READ: All appointments for a selected date.

    @GetMapping
    public List<AppointmentResponse> getAppointmentsByDate(
        @RequestParam
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate date
    ) {
        return managementService.getAppointmentsByDate(date);
    }

    // READ: One appointment.

    @GetMapping("/{id}")
    public AppointmentResponse getAppointmentById(
        @PathVariable Long id
    ) {
        return managementService.getAppointmentById(id);
    }

    // UPDATE: Appointment status.

    @PatchMapping("/{id}/status")
    public AppointmentResponse updateAppointmentStatus(
        @PathVariable Long id,
        @Valid @RequestBody UpdateAppointmentStatusRequest request
    ) {
        return managementService.updateAppointmentStatus(
            id,
            request
        );
    }
}
