
package com.pearlnails.backend.appointment;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.pearlnails.backend.appointment.dto.AvailableTimeSlotResponse;
import com.pearlnails.backend.common.exception.InvalidOperationException;
import com.pearlnails.backend.common.exception.ResourceNotFoundException;
import com.pearlnails.backend.employee.Employee;
import com.pearlnails.backend.employee.EmployeeRepository;
import com.pearlnails.backend.employeeassignment.EmployeeServiceAssignmentRepository;
import com.pearlnails.backend.servicecatalog.service.ServiceRepository;
import com.pearlnails.backend.scheduling.businesshours.BusinessHours;
import com.pearlnails.backend.scheduling.businesshours.BusinessHoursRepository;
import com.pearlnails.backend.scheduling.workinghours.EmployeeWorkingHours;
import com.pearlnails.backend.scheduling.workinghours.EmployeeWorkingHoursRepository;

@Service
public class AppointmentSlotService {

    private static final int SLOT_INTERVAL_SECONDS = 15 * 60;

    private final AppointmentAvailabilityService availabilityService;
    private final EmployeeRepository employeeRepository;
    private final ServiceRepository serviceRepository;
    private final EmployeeServiceAssignmentRepository assignmentRepository;
    private final BusinessHoursRepository businessHoursRepository;
    private final EmployeeWorkingHoursRepository workingHoursRepository;
    private final ZoneId salonZone;

    public AppointmentSlotService(
        AppointmentAvailabilityService availabilityService,
        EmployeeRepository employeeRepository,
        ServiceRepository serviceRepository,
        EmployeeServiceAssignmentRepository assignmentRepository,
        BusinessHoursRepository businessHoursRepository,
        EmployeeWorkingHoursRepository workingHoursRepository,
        @Value("${app.salon.time-zone:America/Los_Angeles}")
        String salonTimeZone
    ) {
        this.availabilityService = availabilityService;
        this.employeeRepository = employeeRepository;
        this.serviceRepository = serviceRepository;
        this.assignmentRepository = assignmentRepository;
        this.businessHoursRepository = businessHoursRepository;
        this.workingHoursRepository = workingHoursRepository;
        this.salonZone = ZoneId.of(salonTimeZone);
    }

    @Transactional(readOnly = true)
    public List<AvailableTimeSlotResponse> getAvailableSlots(
        Long employeeId,
        Long serviceId,
        LocalDate date
    ) {
        if (employeeId == null || serviceId == null || date == null) {
            throw new InvalidOperationException(
                "Employee, service, and date are required"
            );
        }

        // Validate employee.
        Employee employee = employeeRepository
            .findById(employeeId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Employee not found: " + employeeId
                )
            );

        if (!Boolean.TRUE.equals(employee.getActive())) {
            throw new InvalidOperationException(
                "Employee is inactive"
            );
        }

        // Validate service.
        com.pearlnails.backend.servicecatalog.service.Service
            salonService = serviceRepository
                .findById(serviceId)
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Service not found: " + serviceId
                    )
                );

        if (!Boolean.TRUE.equals(salonService.getActive())
            || !Boolean.TRUE.equals(
                salonService.getCategory().getActive()
            )) {
            throw new InvalidOperationException(
                "Service is inactive"
            );
        }

        if (!assignmentRepository
            .existsByEmployee_IdAndService_Id(
                employeeId, serviceId
            )) {
            throw new InvalidOperationException(
                "Employee is not assigned to this service"
            );
        }

        // Don't offer dates in the past.
        if (date.isBefore(LocalDate.now(salonZone))) {
            return List.of();
        }

        int duration = salonService.getDurationMinutes();
        int buffer = salonService.getBufferMinutes();

        if (duration <= 0 || buffer < 0) {
            throw new InvalidOperationException(
                "Service duration or buffer is invalid"
            );
        }

        long reservationSeconds =
            ((long) duration + buffer) * 60;

        int dayOfWeek = date.getDayOfWeek().getValue();

        // Determine salon opening hours.
        BusinessHours hours = businessHoursRepository
            .findByDayOfWeek(dayOfWeek)
            .orElseThrow(() ->
                new InvalidOperationException(
                    "Salon hours are not configured for this day"
                )
            );

        if (Boolean.TRUE.equals(hours.getClosed())) {
            return List.of();
        }

        if (hours.getOpenTime() == null
            || hours.getCloseTime() == null) {
            throw new InvalidOperationException(
                "Salon opening hours are invalid"
            );
        }

        // Load employee shifts on the selected weekday.
        List<EmployeeWorkingHours> shifts = workingHoursRepository
            .findAllByEmployee_IdAndDayOfWeekOrderByStartTimeAsc(
                employeeId,
                dayOfWeek
            );

        List<AvailableTimeSlotResponse> available =
            new ArrayList<>();

        for (EmployeeWorkingHours shift : shifts) {

            LocalTime effectiveStart =
                shift.getStartTime().isAfter(hours.getOpenTime())
                    ? shift.getStartTime()
                    : hours.getOpenTime();

            LocalTime effectiveEnd =
                shift.getEndTime().isBefore(hours.getCloseTime())
                    ? shift.getEndTime()
                    : hours.getCloseTime();

            // Round up to the next 15-minute boundary.
            int startSeconds = effectiveStart.toSecondOfDay();

            int firstSlot =
                ((startSeconds + SLOT_INTERVAL_SECONDS - 1)
                    / SLOT_INTERVAL_SECONDS)
                    * SLOT_INTERVAL_SECONDS;

            int endSeconds = effectiveEnd.toSecondOfDay();

            for (
                int second = firstSlot;
                (long) second + reservationSeconds <= endSeconds;
                second += SLOT_INTERVAL_SECONDS
            ) {
                LocalTime candidate =
                    LocalTime.ofSecondOfDay(second);

                try {
                    // Reuse the exact booking validation rules.
                    AppointmentAvailabilityService.AvailableSlot slot =
                        availabilityService.validateAvailability(
                            employeeId,
                            serviceId,
                            date,
                            candidate
                        );

                    available.add(new AvailableTimeSlotResponse(
                        candidate.toString(),
                        slot.startsAt(),
                        slot.endsAt(),
                        slot.reservedUntil()
                    ));

                } catch (InvalidOperationException exception) {
                    // Expected for a blocked candidate:
                    // time off, existing bookings, past times, etc.
                    // Do not return that time as an available slot.
                }
            }
        }

        available.sort(
            Comparator.comparing(
                AvailableTimeSlotResponse::startsAt
            )
        );

        return available;
    }
}
