package com.pearlnails.backend.appointment.dto;

import com.pearlnails.backend.appointment.AppointmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateAppointmentStatusRequest(
    @NotNull AppointmentStatus status
) {}
