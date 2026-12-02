
"use client";

import { useRef, useState, type FormEvent } from "react";

import type { SalonService } from "@/lib/api/serviceCatalog";

import {
  type AvailableTimeSlot,
  type AppointmentResponse,
  createAppointment,
  getAvailableSlots,
} from "@/lib/api/appointments";

export interface BookingEmployee {
  id: number;
  name: string;
  serviceIds: number[];
}

interface Props {
  services: SalonService[];
  employees: BookingEmployee[];
}

export default function BookingForm({
  services,
  employees,
}: Props) {
  const [serviceId, setServiceId] = useState(0);
  const [employeeId, setEmployeeId] = useState(0);
  const [date, setDate] = useState("");

  const [slots, setSlots] = useState<AvailableTimeSlot[]>([]);
  const [selectedTime, setSelectedTime] = useState("");
  const [slotsLoaded, setSlotsLoaded] = useState(false);
  const [loadingSlots, setLoadingSlots] = useState(false);

  const [customerName, setCustomerName] = useState("");
  const [customerPhone, setCustomerPhone] = useState("");
  const [customerEmail, setCustomerEmail] = useState("");

  const [booking, setBooking] = useState(false);
  const [errorMessage, setErrorMessage] = useState("");
  const [confirmation, setConfirmation] =
    useState<AppointmentResponse | null>(null);

  // Prevent an older availability request from
  // updating the UI after selections change.
  const requestVersion = useRef(0);

  const selectedService = services.find(
    (service) => service.id === serviceId,
  );

  const qualifiedEmployees = employees.filter(
    (employee) => employee.serviceIds.includes(serviceId),
  );

  const selectedEmployee = employees.find(
    (employee) => employee.id === employeeId,
  );

  function clearSlots() {
    requestVersion.current++;
    setSlots([]);
    setSelectedTime("");
    setSlotsLoaded(false);
    setLoadingSlots(false);
    setErrorMessage("");
  }

  async function loadSlots() {
    if (!serviceId || !employeeId || !date) {
      return;
    }

    const version = ++requestVersion.current;

    setLoadingSlots(true);
    setSlotsLoaded(false);
    setSlots([]);
    setSelectedTime("");
    setErrorMessage("");

    try {
      const result = await getAvailableSlots(
        employeeId,
        serviceId,
        date,
      );

      if (version === requestVersion.current) {
        setSlots(result);
        setSlotsLoaded(true);
      }
    } catch (error) {
      if (version === requestVersion.current) {
        setErrorMessage(
          error instanceof Error
            ? error.message
            : "Unable to load availability",
        );
      }
    } finally {
      if (version === requestVersion.current) {
        setLoadingSlots(false);
      }
    }
  }

  async function handleBooking(
    event: FormEvent<HTMLFormElement>,
  ) {
    event.preventDefault();

    if (!selectedTime || !serviceId || !employeeId || !date) {
      return;
    }

    if (!customerPhone.trim() && !customerEmail.trim()) {
      setErrorMessage("Enter a phone number or email address.");
      return;
    }

    setBooking(true);
    setErrorMessage("");

    try {
      const result = await createAppointment({
        employeeId,
        serviceId,
        appointmentDate: date,
        startTime: selectedTime,
        customerName: customerName.trim(),
        customerPhone: customerPhone.trim() || null,
        customerEmail: customerEmail.trim() || null,
      });

      setConfirmation(result);
    } catch (error) {
      const message =
        error instanceof Error
          ? error.message
          : "Unable to complete booking";

      // The selected time may no longer be available.
      await loadSlots();
      setErrorMessage(message);
    } finally {
      setBooking(false);
    }
  }

  if (confirmation) {
    return (
      <section className="rounded-xl border border-neutral-200 bg-white p-6 shadow-sm">
        <h2 className="text-2xl font-semibold">
          Appointment Confirmed!
        </h2>

        <p className="mt-3 text-neutral-600">
          Your appointment has been saved successfully.
        </p>

        <dl className="mt-6 grid gap-3 text-sm">
          <div>
            <dt className="text-neutral-500">Confirmation number</dt>
            <dd className="font-medium">#{confirmation.id}</dd>
          </div>

          <div>
            <dt className="text-neutral-500">Service</dt>
            <dd>{confirmation.serviceName}</dd>
          </div>

          <div>
            <dt className="text-neutral-500">Technician</dt>
            <dd>{selectedEmployee?.name}</dd>
          </div>

          <div>
            <dt className="text-neutral-500">Date</dt>
            <dd>{date}</dd>
          </div>

          <div>
            <dt className="text-neutral-500">Time</dt>
            <dd>{selectedTime} (salon local time)</dd>
          </div>

          <div>
            <dt className="text-neutral-500">Price</dt>
            <dd>${confirmation.priceAtBooking.toFixed(2)}</dd>
          </div>
        </dl>

        <button
          type="button"
          onClick={() => window.location.reload()}
          className="mt-6 rounded-lg bg-neutral-900 px-4 py-2 text-white"
        >
          Book another appointment
        </button>
      </section>
    );
  }

  return (
    <div className="space-y-8">
      <section className="rounded-xl border border-neutral-200 bg-white p-6 shadow-sm">
        <h2 className="text-2xl font-semibold">
          1. Choose a service
        </h2>

        <select
          value={serviceId}
          onChange={(event) => {
            setServiceId(Number(event.target.value));
            setEmployeeId(0);
            clearSlots();
          }}
          className="mt-4 w-full rounded-lg border border-neutral-300 bg-white p-3"
        >
          <option value={0}>Select a service</option>

          {services.map((service) => (
            <option key={service.id} value={service.id}>
              {service.name} — ${service.price.toFixed(2)}
              {" · "}
              {service.durationMinutes} min
            </option>
          ))}
        </select>
      </section>

      {serviceId !== 0 && (
        <section className="rounded-xl border border-neutral-200 bg-white p-6 shadow-sm">
          <h2 className="text-2xl font-semibold">
            2. Choose a technician
          </h2>

          <select
            value={employeeId}
            onChange={(event) => {
              setEmployeeId(Number(event.target.value));
              clearSlots();
            }}
            className="mt-4 w-full rounded-lg border border-neutral-300 bg-white p-3"
          >
            <option value={0}>Select a technician</option>

            {qualifiedEmployees.map((employee) => (
              <option key={employee.id} value={employee.id}>
                {employee.name}
              </option>
            ))}
          </select>

          {qualifiedEmployees.length === 0 && (
            <p className="mt-3 text-sm text-neutral-500">
              No technicians are assigned to this service.
            </p>
          )}
        </section>
      )}

      {employeeId !== 0 && (
        <section className="rounded-xl border border-neutral-200 bg-white p-6 shadow-sm">
          <h2 className="text-2xl font-semibold">
            3. Choose a date and time
          </h2>

          <label className="mt-4 grid max-w-sm gap-2">
            <span className="text-sm font-medium">
              Appointment date
            </span>

            <input
              type="date"
              value={date}
              onChange={(event) => {
                setDate(event.target.value);
                clearSlots();
              }}
              className="rounded-lg border border-neutral-300 bg-white p-3"
            />
          </label>

          <button
            type="button"
            onClick={loadSlots}
            disabled={!date || loadingSlots}
            className="mt-4 rounded-lg bg-neutral-900 px-4 py-2 text-white disabled:opacity-50"
          >
            {loadingSlots
              ? "Loading available times..."
              : "Find available times"}
          </button>

          {slotsLoaded && slots.length === 0 && (
            <p className="mt-4 text-neutral-500">
              No available times for this date. Try another day.
            </p>
          )}

          {slots.length > 0 && (
            <div className="mt-5 grid grid-cols-2 gap-3 sm:grid-cols-4">
              {slots.map((slot) => (
                <button
                  key={slot.startsAt}
                  type="button"
                  onClick={() => {
                    setSelectedTime(slot.startTime);
                    setErrorMessage("");
                  }}
                  className={`rounded-lg border px-3 py-3 text-sm font-medium ${
                    selectedTime === slot.startTime
                      ? "border-neutral-900 bg-neutral-900 text-white"
                      : "border-neutral-300 bg-white hover:bg-neutral-50"
                  }`}
                >
                  {slot.startTime}
                </button>
              ))}
            </div>
          )}
        </section>
      )}

      {selectedTime && selectedService && (
        <section className="rounded-xl border border-neutral-200 bg-white p-6 shadow-sm">
          <h2 className="text-2xl font-semibold">
            4. Confirm appointment
          </h2>

          <p className="mt-2 text-neutral-600">
            {selectedService.name} with {selectedEmployee?.name}
            {" · "}
            {date} at {selectedTime}
          </p>

          <form
            onSubmit={handleBooking}
            className="mt-6 grid gap-4"
          >
            <label className="grid gap-2">
              <span className="text-sm font-medium">Full name</span>
              <input
                type="text"
                value={customerName}
                onChange={(event) =>
                  setCustomerName(event.target.value)
                }
                required
                maxLength={150}
                className="rounded-lg border border-neutral-300 bg-white p-3"
              />
            </label>

            <label className="grid gap-2">
              <span className="text-sm font-medium">Phone</span>
              <input
                type="tel"
                value={customerPhone}
                onChange={(event) =>
                  setCustomerPhone(event.target.value)
                }
                maxLength={30}
                className="rounded-lg border border-neutral-300 bg-white p-3"
              />
            </label>

            <label className="grid gap-2">
              <span className="text-sm font-medium">Email</span>
              <input
                type="email"
                value={customerEmail}
                onChange={(event) =>
                  setCustomerEmail(event.target.value)
                }
                maxLength={255}
                className="rounded-lg border border-neutral-300 bg-white p-3"
              />
            </label>

            <p className="text-sm text-neutral-500">
              Provide at least a phone number or email address.
            </p>

            <button
              type="submit"
              disabled={booking}
              className="rounded-lg bg-neutral-900 px-4 py-3 font-medium text-white disabled:opacity-50"
            >
              {booking ? "Booking..." : "Confirm booking"}
            </button>
          </form>
        </section>
      )}

      {errorMessage && (
        <p role="alert" className="text-sm text-red-600">
          {errorMessage}
        </p>
      )}
    </div>
  );
}
