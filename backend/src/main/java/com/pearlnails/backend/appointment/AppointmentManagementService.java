package com.pearlnails.backend.appointment;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pearlnails.backend.appointment.dto.AppointmentResponse;
import com.pearlnails.backend.appointment.dto.UpdateAppointmentStatusRequest;
import com.pearlnails.backend.common.exception.InvalidOperationException;
import com.pearlnails.backend.common.exception.ResourceNotFoundException;

@Service 
public class AppointmentManagementService {
    
    private final AppointmentRepository appointmentRepository;
    private final ZoneId salonZone;

    public AppointmentManagementService(
        AppointmentRepository appointmentRepository,
        @Value("${app.salon.time-zone:America/Los_Angeles}")
        String salonTimeZone
    ) {
        this.appointmentRepository = appointmentRepository;
        this.salonZone = ZoneId.of(salonTimeZone);
    }

    // READ: Get one appointment by its ID.

    @Transactional(readOnly = true)
    public AppointmentResponse getAppointmentById(Long id) {
        Appointment appointment = findAppointment(id);

        return AppointmentResponse.from(appointment);
    }

    // READ: All appointments starting on a selected salon date.

    @Transactional(readOnly = true)
    public List<AppointmentResponse> getAppointmentsByDate(
        LocalDate date
    ) {
        if (date == null) {
            throw new InvalidOperationException(
                "Appointment date is required"
            );
        }

        OffsetDateTime startOfDay = date
            .atStartOfDay(salonZone)
            .toOffsetDateTime();
        
        OffsetDateTime startOfNextDay = date
            .plusDays(1)
            .atStartOfDay(salonZone)
            .toOffsetDateTime();
        
        return appointmentRepository
            .findAllByStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(
                startOfDay,
                startOfNextDay
            )
            .stream()
            .map(AppointmentResponse::from)
            .toList();
    }

    // UPADTE: Change appointment status.

    @Transactional
    public AppointmentResponse updateAppointmentStatus(
        Long id,
        UpdateAppointmentStatusRequest request
    ) {
        Appointment appointment = findAppointment(id);

        if (request == null || request.status() == null) {
            throw new InvalidOperationException(
                "Appointment status is required"
            );
        }

        AppointmentStatus current = appointment.getStatus();
        AppointmentStatus next = request.status();

        //Repeating the current status is harmless
        if (current == next) {
            return AppointmentResponse.from(appointment);
        }

        // A finalized appointment can not be reopened
        // or changed into another final status.
        if (current != AppointmentStatus.CONFIRMED) {
            throw new InvalidOperationException(
                "Cannot change a finalized appointment"
            );
        }

        // All other valid enum values are terminal statuses
        appointment.setStatus(next);
        
        Appointment saved = 
            appointmentRepository.saveAndFlush(appointment);

        return AppointmentResponse.from(saved);
    }

    // HELPER: Centeralized lookup and 404 handling.

    private Appointment findAppointment(Long id) {
        return appointmentRepository
            .findById(id)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Appointment not found: " + id
                )
        );
    }
}
