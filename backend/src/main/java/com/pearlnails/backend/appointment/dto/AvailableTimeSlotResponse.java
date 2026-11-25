package com.pearlnails.backend.appointment.dto;

import java.time.OffsetDateTime;

public record AvailableTimeSlotResponse(
    String startTime,
    OffsetDateTime startsAt,
    OffsetDateTime endsAt,
    OffsetDateTime reservedUntil
) {}
