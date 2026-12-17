package com.pearlnails.backend.appointment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class AppointmentBufferMigrationTest {

    @Container
    static PostgreSQLContainer postgres =
        new PostgreSQLContainer("postgres:17-alpine");

    @Test
    void shouldNormalizeLegacyBuffersWithoutChangingBookingData() {
        var dataSource = new DriverManagerDataSource(
            postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()
        );
        Flyway.configure().dataSource(dataSource).target("11").load().migrate();
        var jdbc = new JdbcTemplate(dataSource);

        // Exercise all existing statuses, including cancelled reservations.
        int day = 0;
        for (String status : new String[] {
            "CONFIRMED", "COMPLETED", "NO_SHOW", "CANCELLED"
        }) {
            jdbc.update("""
                INSERT INTO appointments (
                    employee_id, service_id, customer_name, customer_phone,
                    customer_email, starts_at, ends_at, reserved_until,
                    service_name, price_at_booking, duration_minutes,
                    buffer_minutes, status
                )
                SELECT 1, 1, 'Existing Customer', '7145551000',
                    'customer@example.com',
                    TIMESTAMPTZ '2030-01-01 10:00:00+00' + ? * INTERVAL '1 day',
                    TIMESTAMPTZ '2030-01-01 10:30:00+00' + ? * INTERVAL '1 day',
                    TIMESTAMPTZ '2030-01-01 10:35:00+00' + ? * INTERVAL '1 day',
                    'Original Service Name', 29.50, 30, 5, ?
                """, day, day, day, status);
            day++;
        }

        var appointments = jdbc.queryForList("SELECT * FROM appointments ORDER BY id");
        var services = jdbc.queryForList("SELECT * FROM services ORDER BY id");
        assertTrue(services.stream().anyMatch(row -> (Integer) row.get("buffer_minutes") > 0));

        Flyway.configure().dataSource(dataSource).load().migrate();

        // Compare every column, allowing only the two intended changes.
        appointments.forEach(row -> {
            row.put("buffer_minutes", 0);
            row.put("reserved_until", row.get("ends_at"));
        });
        services.forEach(row -> row.put("buffer_minutes", 0));
        assertEquals(appointments,
            jdbc.queryForList("SELECT * FROM appointments ORDER BY id"));
        assertEquals(services,
            jdbc.queryForList("SELECT * FROM services ORDER BY id"));

        assertConstraint(jdbc,
            "UPDATE services SET buffer_minutes = 5 WHERE id = 1",
            "services_buffer_zero");
        assertConstraint(jdbc,
            "UPDATE appointments SET buffer_minutes = 5 WHERE id = 1",
            "appointments_buffer_zero");
        assertConstraint(jdbc,
            "UPDATE appointments SET reserved_until = ends_at + INTERVAL '5 minutes' WHERE id = 1",
            "appointments_no_extra_reserved_time");

        assertEquals(1, jdbc.queryForObject("""
            SELECT count(*) FROM pg_constraint
            WHERE conrelid = 'appointments'::regclass
              AND conname = 'appointments_no_employee_overlap'
              AND contype = 'x'
            """, Integer.class));
    }

    private void assertConstraint(JdbcTemplate jdbc, String sql, String name) {
        var exception = assertThrows(DataIntegrityViolationException.class,
            () -> jdbc.update(sql));
        assertTrue(exception.getMostSpecificCause().getMessage().contains(name));
    }
}
