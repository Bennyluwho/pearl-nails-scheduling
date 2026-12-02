const API_BASE_URL =
    process.env.NEXT_PUBLIC_API_BASE_URL ??
    "http://localhost:8080/api";

export interface AvailableTimeSlot {
    startTime: string;
    startsAt: string;
    endsAt: string;
}

export interface CreateAppointmentRequest {
    employeeId: number;
    serviceId: number;
    customerName: string;
    customerPhone: string | null;
    customerEmail: string | null;
    appointmentDate: string;
    startTime: string;
}

export interface AppointmentResponse {
    id: number;
    employeeId: number;
    serviceId: number;
    customerName: string;
    startsAt: string;
    endsAt: string;
    serviceName: string;
    priceAtBooking: number;
    status: string;
}

export class BookingApiError extends Error {
    constructor(
        message: string,
        public status: number,
    ) {
        super(message);
    }
}

async function throwApiError(
    response: Response,
    fallback: string,
): Promise<never> {
    const body = await response.json().catch(()  => null);

    throw new BookingApiError(
        body?.message ?? fallback,
        response.status,
    );
}

export async function getAvailableSlots(
    employeeId: number,
    serviceId: number,
    date: string,
): Promise<AvailableTimeSlot[]> {
    const params = new URLSearchParams({
        employeeId: String(employeeId),
        serviceId: String(serviceId),
        date,
    });

    const response = await fetch(
        `${API_BASE_URL}/availability?${params}`,
        { cache: "no-store" },
    );

    if (!response.ok) {
        return throwApiError(
            response,
            "Failed to load available times",
        );
    }

    return response.json();
}

export async function createAppointment(
    request: CreateAppointmentRequest,
): Promise<AppointmentResponse> {
    const response = await fetch(
        `${API_BASE_URL}/appointments`,
        {
            method: "POST",
            headers: {
                "Content-Type": "application/json",
            },
            body: JSON.stringify(request),
        },
    );

    if (!response.ok) {
        return throwApiError(
            response,
            "Failed to book appointment",
        );
    }

    return response.json();
}