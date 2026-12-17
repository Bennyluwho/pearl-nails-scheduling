
-- Phase 8: Remove buffer time from salon scheduling.
-- Existing schema fields remain temporarily for compatibility.

-- Reset configured service buffers.
UPDATE services
SET buffer_minutes = 0
WHERE buffer_minutes <> 0;

-- Normalize existing demo appointments.
-- Their booking duration and price remain unchanged.
UPDATE appointments
SET
    buffer_minutes = 0,
    reserved_until = ends_at
WHERE buffer_minutes <> 0
   OR reserved_until <> ends_at;

-- Prevent new nonzero buffers.
ALTER TABLE services
ADD CONSTRAINT services_buffer_zero
CHECK (buffer_minutes = 0);

ALTER TABLE appointments
ADD CONSTRAINT appointments_buffer_zero
CHECK (buffer_minutes = 0);

ALTER TABLE appointments
ADD CONSTRAINT appointments_no_extra_reserved_time
CHECK (reserved_until = ends_at);
