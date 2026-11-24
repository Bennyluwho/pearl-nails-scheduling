package com.pearlnails.backend.appointment;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

import com.pearlnails.backend.appointment.dto.AppointmentResponse;
import com.pearlnails.backend.appointment.dto.CreateAppointmentRequest;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    
    private final AppointmentService appointmentService;

    public AppointmentController(
        AppointmentService appointmentService
    ) {
        this.appointmentService = appointmentService;
    }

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
}
