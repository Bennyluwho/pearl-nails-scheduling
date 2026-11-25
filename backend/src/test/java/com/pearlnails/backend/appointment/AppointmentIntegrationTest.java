
package com.pearlnails.backend.appointment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AppointmentIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
        new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final AtomicInteger COUNTER =
        new AtomicInteger();

    private static final ZoneId SALON_ZONE =
        ZoneId.of("America/Los_Angeles");

    private record TestSetup(
        Long employeeId,
        Long serviceId
    ) {}

    // TEST 1: Successfully create an appointment.

    @Test
    void shouldCreateAppointment() throws Exception {
        TestSetup setup = createSetup(true);

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.status").value("CONFIRMED"))
            .andExpect(jsonPath("$.employeeId").value(setup.employeeId()))
            .andExpect(jsonPath("$.serviceId").value(setup.serviceId()))
            .andExpect(jsonPath("$.customerName").value("Appointment Test"))
            .andExpect(jsonPath("$.priceAtBooking").value(25.0))
            .andExpect(jsonPath("$.durationMinutes").value(30))
            .andExpect(jsonPath("$.bufferMinutes").value(5));

        assertEquals(
            1,
            appointmentRepository
                .findAllByEmployee_IdOrderByStartsAtDesc(
                    setup.employeeId()
                ).size()
        );
    }

    // TEST 2: Accept email-only bookings.

    @Test
    void shouldAllowEmailOnly() throws Exception {
        TestSetup setup = createSetup(true);

        book(setup, date(), "10:00", null, "test@example.com")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.customerEmail")
                .value("test@example.com"));
    }

    // TEST 3: Reject bookings without contact information.

    @Test
    void shouldRejectMissingContact() throws Exception {
        TestSetup setup = createSetup(true);

        book(setup, date(), "10:00", null, null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Customer phone or email is required"));
    }

    // TEST 4: Validate required request fields.

    @Test
    void shouldRejectInvalidRequest() throws Exception {
        mockMvc.perform(
            post("/api/appointments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "customerName": "",
                      "customerPhone": "7145551000"
                    }
                    """)
        )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Validation failed"))
            .andExpect(jsonPath("$.validationErrors.employeeId").exists())
            .andExpect(jsonPath("$.validationErrors.serviceId").exists())
            .andExpect(jsonPath("$.validationErrors.customerName").exists());
    }

    // TEST 5: Reject an unqualified employee.

    @Test
    void shouldRejectUnassignedService() throws Exception {
        TestSetup setup = createSetup(false);

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Employee is not assigned to this service"));
    }

    // TEST 6: Reject an inactive employee.

    @Test
    void shouldRejectInactiveEmployee() throws Exception {
        TestSetup setup = createSetup(true);

        mockMvc.perform(
            patch("/api/employees/{id}", setup.employeeId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"active": false}
                    """)
        )
            .andExpect(status().isOk());

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Employee is inactive"));
    }

    // TEST 7: Reject appointments on closed days.

    @Test
    void shouldRejectClosedDay() throws Exception {
        TestSetup setup = createSetup(true);

        // Sunday is closed in the V8 migration.
        LocalDate sunday = date().plusDays(6);

        book(setup, sunday, "10:00", "7145551000", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Salon is closed on this day"));
    }

    // TEST 8: Reject appointments during employee time off.

    @Test
    void shouldRejectEmployeeTimeOff() throws Exception {
        TestSetup setup = createSetup(true);

        mockMvc.perform(
            post(
                "/api/employees/{id}/time-off",
                setup.employeeId()
            )
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "timeOffDate": "%s",
                      "fullDay": false,
                      "startTime": "10:15",
                      "endTime": "11:00"
                    }
                    """.formatted(date()))
        )
            .andExpect(status().isCreated());

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Employee has time off during this appointment"));
    }

    // TEST 9: Reject overlapping appointments.

    @Test
    void shouldRejectAppointmentOverlap() throws Exception {
        TestSetup setup = createSetup(true);

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isCreated());

        book(setup, date(), "10:20", "7145551001", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value(
                    "Employee already has an appointment during this time"
                ));

        assertEquals(
            1,
            appointmentRepository
                .findAllByEmployee_IdOrderByStartsAtDesc(
                    setup.employeeId()
                ).size()
        );
    }

    // TEST 10: Respect the service buffer.

    @Test
    void shouldRespectBufferTime() throws Exception {
        TestSetup setup = createSetup(true);

        // 10:00 to 10:30, reserved until 10:35.
        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isCreated());

        book(setup, date(), "10:30", "7145551001", null)
            .andExpect(status().isBadRequest());

        // Starting exactly when the buffer ends is allowed.
        book(setup, date(), "10:35", "7145551002", null)
            .andExpect(status().isCreated());
    }

    // TEST 11: Two employees can book the same time.

    @Test
    void shouldAllowDifferentEmployeesAtSameTime()
        throws Exception {

        TestSetup first = createSetup(true);
        TestSetup second = createSetup(true);

        book(first, date(), "10:00", "7145551000", null)
            .andExpect(status().isCreated());

        book(second, date(), "10:00", "7145551001", null)
            .andExpect(status().isCreated());
    }

    // TEST 12: PostgreSQL itself must prevent overlaps.
    // This bypasses the availability service deliberately.

    @Test
    void shouldEnforceDatabaseOverlapConstraint()
        throws Exception {

        TestSetup setup = createSetup(true);

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isCreated());

        ZonedDateTime overlapStart =
            ZonedDateTime.of(
                date(),
                LocalTime.of(10, 15),
                SALON_ZONE
            );

        assertThrows(
            DataIntegrityViolationException.class,
            () -> jdbcTemplate.update("""
                INSERT INTO appointments (
                    employee_id,
                    service_id,
                    customer_name,
                    customer_phone,
                    starts_at,
                    ends_at,
                    reserved_until,
                    service_name,
                    price_at_booking,
                    duration_minutes,
                    buffer_minutes
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                setup.employeeId(),
                setup.serviceId(),
                "Database Conflict Test",
                "7145551003",
                overlapStart.toOffsetDateTime(),
                overlapStart.plusMinutes(30).toOffsetDateTime(),
                overlapStart.plusMinutes(35).toOffsetDateTime(),
                "Test Service",
                new BigDecimal("25.00"),
                30,
                5
            )
        );
    }

    // TEST 13: List valid start times for a Monday shift.

    @Test
    void shouldReturnAvailableBookingSlots() throws Exception {
        TestSetup setup = createSetup(true);

        availability(setup, date())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].startTime", hasItem("09:00")))
            .andExpect(jsonPath("$[*].startTime", hasItem("16:15")))
            .andExpect(jsonPath("$[*].startTime",
                not(hasItem("16:30"))));
    }

    // TEST 14: Exclude times overlapping existing appointments.

    @Test
    void shouldExcludeBookedSlots() throws Exception {
        TestSetup setup = createSetup(true);

        book(setup, date(), "10:00", "7145551000", null)
            .andExpect(status().isCreated());

        availability(setup, date())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].startTime",
                not(hasItem("09:30"))))
            .andExpect(jsonPath("$[*].startTime",
                not(hasItem("10:00"))))
            .andExpect(jsonPath("$[*].startTime",
                not(hasItem("10:30"))))
            .andExpect(jsonPath("$[*].startTime",
                hasItem("10:45")));
    }

    // TEST 15: Exclude times overlapping employee time off.

    @Test
    void shouldExcludeTimeOffSlots() throws Exception {
        TestSetup setup = createSetup(true);

        mockMvc.perform(
            post("/api/employees/{id}/time-off", setup.employeeId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                    "timeOffDate": "%s",
                    "fullDay": false,
                    "startTime": "11:00",
                    "endTime": "12:00"
                    }
                    """.formatted(date()))
        )
            .andExpect(status().isCreated());

        availability(setup, date())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].startTime",
                not(hasItem("10:30"))))
            .andExpect(jsonPath("$[*].startTime",
                not(hasItem("11:00"))))
            .andExpect(jsonPath("$[*].startTime",
                hasItem("12:00")));
    }

    // TEST 16: Return no slots when the salon is closed.

    @Test
    void shouldReturnNoSlotsOnClosedDay() throws Exception {
        TestSetup setup = createSetup(true);

        LocalDate sunday = date().plusDays(6);

        availability(setup, sunday)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    // TEST 17: Reject an employee not found.

    @Test
    void shouldRejectMissingEmployeeForAvailability()
        throws Exception {

        TestSetup setup = createSetup(true);

        mockMvc.perform(
            get("/api/availability")
                .param("employeeId", "999999")
                .param("serviceId", setup.serviceId().toString())
                .param("date", date().toString())
        )
            .andExpect(status().isNotFound());
    }

    // TEST 18: Reject an employee unassigned to the service.

    @Test
    void shouldRejectUnassignedAvailability() throws Exception {
        TestSetup setup = createSetup(false);

        availability(setup, date())
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message")
                .value("Employee is not assigned to this service"));
    }

    // TEST 19: Past dates should have no slots.

    @Test
    void shouldReturnNoSlotsForPastDate() throws Exception {
        TestSetup setup = createSetup(true);

        availability(setup, date().minusYears(1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isEmpty());
    }

    // TEST HELPERS

    private LocalDate date() {
        // Use a future Monday to avoid tests expiring.
        return LocalDate.now(SALON_ZONE)
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            .plusWeeks(2);
    }
    
    private ResultActions availability(
        TestSetup setup,
        LocalDate selectedDate
    ) throws Exception {
        return mockMvc.perform(
            get("/api/availability")
                .param("employeeId", setup.employeeId().toString())
                .param("serviceId", setup.serviceId().toString())
                .param("date", selectedDate.toString())
        );
    }

    private TestSetup createSetup(boolean assignService)
        throws Exception {

        int number = COUNTER.incrementAndGet();

        // Create employee.
        Long employeeId = id(
            mockMvc.perform(
                post("/api/employees")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "firstName": "Booking",
                          "lastName": "Test%d"
                        }
                        """.formatted(number))
            )
                .andExpect(status().isCreated())
                .andReturn()
        );

        // Create category.
        Long categoryId = id(
            mockMvc.perform(
                post("/api/service-categories")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "name": "Booking Category %d"
                        }
                        """.formatted(number))
            )
                .andExpect(status().isCreated())
                .andReturn()
        );

        // Create service with a 30-minute duration
        // and a 5-minute buffer.
        Long serviceId = id(
            mockMvc.perform(
                post("/api/services")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "categoryId": %d,
                          "name": "Booking Service %d",
                          "price": 25.00,
                          "durationMinutes": 30,
                          "bufferMinutes": 5
                        }
                        """.formatted(categoryId, number))
            )
                .andExpect(status().isCreated())
                .andReturn()
        );

        if (assignService) {
            mockMvc.perform(
                post(
                    "/api/employees/{employeeId}/services/{serviceId}",
                    employeeId,
                    serviceId
                )
            )
                .andExpect(status().isCreated());
        }

        // Create a Monday 9 AM to 5 PM shift.
        mockMvc.perform(
            post(
                "/api/employees/{employeeId}/working-hours",
                employeeId
            )
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "dayOfWeek": 1,
                      "startTime": "09:00",
                      "endTime": "17:00"
                    }
                    """)
        )
            .andExpect(status().isCreated());

        return new TestSetup(employeeId, serviceId);
    }

    private ResultActions book(
        TestSetup setup,
        LocalDate appointmentDate,
        String time,
        String phone,
        String email
    ) throws Exception {

        return mockMvc.perform(
            post("/api/appointments")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "employeeId": %d,
                      "serviceId": %d,
                      "customerName": "Appointment Test",
                      "customerPhone": %s,
                      "customerEmail": %s,
                      "appointmentDate": "%s",
                      "startTime": "%s"
                    }
                    """.formatted(
                        setup.employeeId(),
                        setup.serviceId(),
                        jsonValue(phone),
                        jsonValue(email),
                        appointmentDate,
                        time
                    ))
        );
    }

    private String jsonValue(String value) {
        return value == null
            ? "null"
            : "\"" + value + "\"";
    }

    private Long id(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(
            result.getResponse().getContentAsString()
        );

        return body.get("id").asLong();
    }
}
