
"use client";

import { useEffect, useState } from "react";

import type { Employee } from "@/lib/api/employees";

import {
  type AppointmentResponse,
  type AppointmentStatus,
  getAppointmentsByDate,
  updateAppointmentStatus,
} from "@/lib/api/appointments";

interface Props {
  employees: Employee[];
}

const SALON_ZONE = "America/Los_Angeles";

function todayInSalon(): string {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: SALON_ZONE,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date());

  const values = Object.fromEntries(
    parts.map((part) => [part.type, part.value]),
  );

  return `${values.year}-${values.month}-${values.day}`;
}

function formatTime(timestamp: string): string {
  return new Date(timestamp).toLocaleTimeString("en-US", {
    timeZone: SALON_ZONE,
    hour: "numeric",
    minute: "2-digit",
  });
}

function readableStatus(status: AppointmentStatus): string {
  return status.replace("_", " ");
}

export default function AppointmentDashboard({
  employees,
}: Props) {
  const [date, setDate] = useState(todayInSalon);
  const [appointments, setAppointments] =
    useState<AppointmentResponse[]>([]);

  const [loading, setLoading] = useState(true);
  const [pendingId, setPendingId] = useState<number | null>(null);
  const [revision, setRevision] = useState(0);

  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  // Reload when the selected date or revision changes.
  useEffect(() => {
    let active = true;

    setLoading(true);
    setError("");

    getAppointmentsByDate(date)
      .then((data) => {
        if (active) {
          setAppointments(data);
        }
      })
      .catch((err) => {
        if (active) {
          setAppointments([]);
          setError(
            err instanceof Error
              ? err.message
              : "Unable to load appointments",
          );
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [date, revision]);

  function getEmployeeName(employeeId: number): string {
    const employee = employees.find(
      (item) => item.id === employeeId,
    );

    if (!employee) {
      return `Employee #${employeeId}`;
    }

    return (
      employee.displayName ||
      `${employee.firstName} ${employee.lastName}`
    );
  }

  async function changeStatus(
    appointment: AppointmentResponse,
    status: AppointmentStatus,
  ) {
    const confirmed = window.confirm(
      `Change appointment #${appointment.id} to ${readableStatus(status)}? ` +
      "This status change cannot be reversed through the app.",
    );

    if (!confirmed) {
      return;
    }

    setPendingId(appointment.id);
    setError("");
    setMessage("");

    try {
      const updated = await updateAppointmentStatus(
        appointment.id,
        status,
      );

      setAppointments((current) =>
        current.map((item) =>
          item.id === updated.id ? updated : item,
        ),
      );

      setMessage(
        `Appointment #${appointment.id} updated to ${readableStatus(status)}.`,
      );

      // Refresh from PostgreSQL.
      setRevision((value) => value + 1);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Unable to update appointment",
      );
    } finally {
      setPendingId(null);
    }
  }

  const confirmed = appointments.filter(
    (appointment) => appointment.status === "CONFIRMED",
  ).length;

  const completed = appointments.filter(
    (appointment) => appointment.status === "COMPLETED",
  ).length;

  const cancelled = appointments.filter(
    (appointment) => appointment.status === "CANCELLED",
  ).length;

  return (
    <div className="space-y-8">
      {/* DATE SELECTION */}

      <section className="rounded-xl border border-neutral-200 bg-white p-6">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <label className="grid gap-2">
            <span className="text-sm font-medium">
              Appointment date
            </span>

            <input
              type="date"
              value={date}
              onChange={(event) => {
                setDate(event.target.value);
                setMessage("");
              }}
              className="rounded-lg border border-neutral-300 bg-white p-3"
            />
          </label>

          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => setDate(todayInSalon())}
              className="rounded-lg border border-neutral-300 px-4 py-2 text-sm"
            >
              Today
            </button>

            <button
              type="button"
              onClick={() =>
                setRevision((value) => value + 1)
              }
              disabled={loading}
              className="rounded-lg bg-neutral-900 px-4 py-2 text-sm text-white disabled:opacity-50"
            >
              Refresh
            </button>
          </div>
        </div>
      </section>

      {/* DAILY SUMMARY */}

      <section className="grid gap-4 sm:grid-cols-4">
        {[
          { label: "Total bookings", value: appointments.length },
          { label: "Confirmed", value: confirmed },
          { label: "Completed", value: completed },
          { label: "Cancelled", value: cancelled },
        ].map((stat) => (
          <div
            key={stat.label}
            className="rounded-xl border border-neutral-200 bg-white p-5"
          >
            <p className="text-sm text-neutral-500">
              {stat.label}
            </p>

            <p className="mt-2 text-3xl font-semibold">
              {stat.value}
            </p>
          </div>
        ))}
      </section>

      {error && (
        <p role="alert" className="rounded-lg bg-red-50 p-4 text-red-700">
          {error}
        </p>
      )}

      {message && (
        <p role="status" className="rounded-lg bg-green-50 p-4 text-green-700">
          {message}
        </p>
      )}

      {/* APPOINTMENT LIST */}

      <section className="rounded-xl border border-neutral-200 bg-white p-6">
        <h2 className="text-xl font-semibold">
          Daily appointments
        </h2>

        <p className="mt-1 text-sm text-neutral-500">
          All appointments for {date}, including cancelled bookings.
        </p>

        {loading ? (
          <p className="mt-6 text-neutral-500">
            Loading appointments...
          </p>
        ) : appointments.length === 0 ? (
          <p className="mt-6 text-neutral-500">
            No appointments found for this date.
          </p>
        ) : (
          <div className="mt-6 divide-y divide-neutral-200">
            {appointments.map((appointment) => (
              <article
                key={appointment.id}
                className="grid gap-4 py-5 lg:grid-cols-[110px_1fr_auto]"
              >
                {/* TIME */}

                <div>
                  <p className="font-semibold">
                    {formatTime(appointment.startsAt)}
                  </p>

                  <p className="text-xs text-neutral-500">
                    to {formatTime(appointment.endsAt)}
                  </p>

                  <p className="mt-1 text-xs text-neutral-400">
                    #{appointment.id}
                  </p>
                </div>

                {/* CUSTOMER AND SERVICE */}

                <div>
                  <h3 className="font-semibold">
                    {appointment.customerName}
                  </h3>

                  <p className="mt-1 text-sm text-neutral-600">
                    {appointment.serviceName}
                    {" · "}
                    ${appointment.priceAtBooking.toFixed(2)}
                  </p>

                  <p className="mt-1 text-sm text-neutral-600">
                    Technician:{" "}
                    {getEmployeeName(appointment.employeeId)}
                  </p>

                  {appointment.customerPhone && (
                    <p className="mt-1 text-sm text-neutral-500">
                      {appointment.customerPhone}
                    </p>
                  )}

                  {appointment.customerEmail && (
                    <p className="text-sm text-neutral-500">
                      {appointment.customerEmail}
                    </p>
                  )}
                </div>

                {/* STATUS AND ACTIONS */}

                <div className="flex flex-col items-start gap-3 lg:items-end">
                  <span className="rounded-full bg-neutral-100 px-3 py-1 text-xs font-semibold">
                    {readableStatus(appointment.status)}
                  </span>

                  {appointment.status === "CONFIRMED" && (
                    <div className="flex flex-wrap gap-2 lg:justify-end">
                      {(
                        [
                          "COMPLETED",
                          "NO_SHOW",
                          "CANCELLED",
                        ] as AppointmentStatus[]
                      ).map((status) => (
                        <button
                          key={status}
                          type="button"
                          disabled={pendingId !== null || loading}
                          onClick={() =>
                            changeStatus(appointment, status)
                          }
                          className="rounded-lg border border-neutral-300 px-3 py-2 text-xs font-medium hover:bg-neutral-50 disabled:opacity-50"
                        >
                          {pendingId === appointment.id
                            ? "Saving..."
                            : readableStatus(status)}
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              </article>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
