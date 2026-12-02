
import BookingForm from "@/components/booking/BookingForm";

import { getEmployees, getEmployeeServices } from "@/lib/api/employees";
import {
  getServices,
  getServiceCategories,
} from "@/lib/api/serviceCatalog";

export default async function BookPage() {
  const [employees, services, categories] = await Promise.all([
    getEmployees(),
    getServices(),
    getServiceCategories(),
  ]);

  const activeCategoryIds = new Set(
    categories
      .filter((category) => category.active)
      .map((category) => category.id),
  );

  const activeServices = services.filter(
    (service) =>
      service.active &&
      activeCategoryIds.has(service.categoryId),
  );

  const activeEmployees = employees.filter(
    (employee) => employee.active,
  );

  const bookingEmployees = await Promise.all(
    activeEmployees.map(async (employee) => {
      const assignedServices =
        await getEmployeeServices(employee.id);

      return {
        id: employee.id,
        name:
          employee.displayName ||
          `${employee.firstName} ${employee.lastName}`,
        serviceIds: assignedServices.map(
          (service) => service.id,
        ),
      };
    }),
  );

  return (
    <main className="min-h-screen bg-neutral-50 p-8 text-neutral-900">
      <div className="mx-auto max-w-4xl">
        <header className="mb-10">
          <p className="text-sm font-medium uppercase tracking-widest text-neutral-500">
            Pearl Nails
          </p>

          <h1 className="mt-2 text-4xl font-semibold tracking-tight">
            Book an Appointment
          </h1>

          <p className="mt-3 text-neutral-600">
            Choose a service, technician, and available time.
          </p>
        </header>

        <BookingForm
          services={activeServices}
          employees={bookingEmployees}
        />
      </div>
    </main>
  );
}
