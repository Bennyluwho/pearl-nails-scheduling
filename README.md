# Pearl Nails Scheduling

A full-stack salon scheduling and appointment booking platform built with Java Spring Boot, PostgreSQL, and Next.js.

The application helps salon owners manage service catalogs, pricing, technicians, employee schedules, time off, and customer appointments. It is being developed for a real nail salon, with the longer-term goal of replacing third-party booking tools.

## Project Status

**Active development — booking engine implemented, customer booking frontend in progress.**

### Implemented Features

- **Service Management:** Create, update, deactivate, and organize salon services and categories, including pricing, duration, and buffer times.
- **Employee Management:** Manage technicians and their service qualifications.
- **Salon Scheduling:** Configure business hours, employee weekly shifts, and full-day or partial-day time off.
- **Appointment Booking API:** Validate and create appointments with customer information and service snapshots.
- **Availability Engine:** Generate available booking times based on business hours, employee shifts, time off, service qualifications, and existing appointments.
- **Double-Booking Protection:** PostgreSQL exclusion constraints prevent overlapping employee reservations.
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