# Pearl Nails Scheduling

A full-stack salon scheduling and appointment booking platform built with Java Spring Boot, PostgreSQL, and Next.js.

The application helps salon owners manage service catalogs, pricing, technicians, employee schedules, time off, and customer appointments. It is being developed for a real nail salon, with the longer-term goal of replacing third-party booking tools.

## Project Status

**Functional local MVP — being developed into a polished interactive client demo.**

The booking engine and admin interfaces support local use. Authentication, deployment, and operational hardening remain in progress; the project is not production ready.

### Implemented Features

- **Service Management:** Create, update, deactivate, and organize salon services and categories, including pricing and duration.
- **Employee Management:** Manage technicians and their service qualifications.
- **Salon Scheduling:** Configure business hours, employee weekly shifts, and full-day or partial-day time off.
- **Appointment Booking API:** Validate and create appointments with customer information and service snapshots.
- **Availability Engine:** Generate available booking times based on business hours, employee shifts, time off, service qualifications, and existing appointments.
- **Double-Booking Protection:** PostgreSQL exclusion constraints prevent overlapping employee reservations.
- **Back-to-Back Booking:** Scheduling uses only the service duration, with no buffer minutes. A 30-minute appointment at 10:00 ends at 10:30, and the same technician can accept another appointment at 10:30.
- **Integration Testing:** JUnit, MockMvc, and Testcontainers with PostgreSQL.

### In Progress

- Customer-facing appointment booking interface
- Appointment viewing and cancellation
- Authentication and authorization
- Production deployment and operational hardening

## Technology Stack

**Frontend:** Next.js, React, TypeScript, Tailwind CSS

**Backend:** Java 21, Spring Boot, Spring Data JPA, Jakarta Validation

**Database:** PostgreSQL, Flyway

**Development & Testing:** Docker Compose, Maven, JUnit, MockMvc, Testcontainers

## Architecture

The Next.js frontend communicates with a Spring Boot REST API. The backend handles scheduling validation, business rules, persistence, and appointment creation.

PostgreSQL stores the service catalog, employee schedules, time-off records, and appointments, while Flyway manages schema migrations.

## Scheduling and Buffer Compatibility

Business hours, employee shifts, time off, and existing appointments are checked against the actual appointment duration. Confirmed, completed, and no-show appointments block overlaps; cancelled appointments release their slots. Overlapping appointments still fail validation, and the database exclusion constraint protects against simultaneous bookings.

A conflicting booking returns HTTP 400 during availability validation or HTTP 409 if another request wins the database race. A database deadlock during simultaneous inserts also returns HTTP 409 so the client can refresh and try again.

The schema and API temporarily retain `buffer_minutes` / `bufferMinutes` and `reserved_until` / `reservedUntil`. Buffers are always zero and the reserved end equals the service end. Service creation and editing accept an omitted or zero buffer and reject explicit nonzero buffers with HTTP 400. Admin forms omit the field.

Migration `V12__remove__appointment_buffers.sql` clears existing service buffers and normalizes existing appointment reservations, then adds constraints enforcing these rules. It preserves appointment IDs, prices, statuses, customer details, start times, and end times. Migrations V1–V11 and the overlap exclusion constraint remain unchanged.

Before starting the backend against a persistent development database, inspect the affected rows using these read-only queries:

```sql
SELECT id, name, buffer_minutes
FROM services
WHERE buffer_minutes <> 0;

SELECT id, status, starts_at, ends_at, reserved_until, buffer_minutes,
       reserved_until - ends_at AS released_reservation_time
FROM appointments
WHERE buffer_minutes <> 0 OR reserved_until <> ends_at;
```

Normalizing a reservation releases its old buffer time for new bookings. Review that effect before applying V12 to persistent data. The test suite uses disposable PostgreSQL containers; it does not migrate the local development database. Production reservations require a separate review before migration. Never edit an already applied migration or reset database volumes to apply this change.

## Verification

With Docker running:

```bash
cd backend
./mvnw clean test
cd ../frontend
npm run lint
npx tsc --noEmit
npm run build
```

Integration tests cover back-to-back and conflicting bookings, concurrent booking requests, time off, cancellation, terminal appointment statuses, the final available slot before shift end, and rejecting nonzero service buffers. A migration test upgrades legacy data from V11 and verifies that booking details and database protections survive.
