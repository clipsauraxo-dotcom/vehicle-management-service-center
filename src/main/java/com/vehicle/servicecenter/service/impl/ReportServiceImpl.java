package com.vehicle.servicecenter.service.impl;

import com.vehicle.servicecenter.dto.MechanicWorkloadDto;
import com.vehicle.servicecenter.entity.*;
import com.vehicle.servicecenter.enums.PaymentStatus;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.MechanicService;
import com.vehicle.servicecenter.service.ReportService;
import com.vehicle.servicecenter.util.CsvExporter;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

@Service
public class ReportServiceImpl implements ReportService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final CustomerRepository customerRepository;
    private final VehicleRepository vehicleRepository;
    private final AppointmentRepository appointmentRepository;
    private final ServiceJobRepository serviceJobRepository;
    private final SparePartRepository sparePartRepository;
    private final MechanicService mechanicService;

    public ReportServiceImpl(InvoiceRepository invoiceRepository,
                             PaymentRepository paymentRepository,
                             CustomerRepository customerRepository,
                             VehicleRepository vehicleRepository,
                             AppointmentRepository appointmentRepository,
                             ServiceJobRepository serviceJobRepository,
                             SparePartRepository sparePartRepository,
                             MechanicService mechanicService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.customerRepository = customerRepository;
        this.vehicleRepository = vehicleRepository;
        this.appointmentRepository = appointmentRepository;
        this.serviceJobRepository = serviceJobRepository;
        this.sparePartRepository = sparePartRepository;
        this.mechanicService = mechanicService;
    }

    private LocalDate[] resolveRange(String period, LocalDate start, LocalDate end) {
        LocalDate today = LocalDate.now();
        if (start != null && end != null) return new LocalDate[]{start, end};
        return switch (period != null ? period.toLowerCase() : "monthly") {
            case "daily" -> new LocalDate[]{today, today};
            case "weekly" -> new LocalDate[]{today.minusDays(6), today};
            case "yearly" -> new LocalDate[]{today.minusDays(364), today};
            default -> new LocalDate[]{today.withDayOfMonth(1), today};
        };
    }

    @Override
    public Map<String, Object> getRevenueReport(String period, LocalDate start, LocalDate end) {
        LocalDate[] range = resolveRange(period, start, end);
        List<Invoice> invoices = invoiceRepository.findByInvoiceDateBetweenOrderByInvoiceDateDesc(range[0], range[1]);
        List<Payment> payments = paymentRepository.findByPaymentDateBetweenOrderByPaymentDateDesc(
                range[0].atStartOfDay(), range[1].atTime(LocalTime.MAX));

        BigDecimal totalBilled = invoices.stream()
                .filter(i -> i.getPaymentStatus() != PaymentStatus.REFUNDED)
                .map(Invoice::getGrandTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCollected = payments.stream()
                .map(p -> p.isRefund() ? p.getAmount().negate() : p.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalGst = invoices.stream()
                .filter(i -> i.getPaymentStatus() != PaymentStatus.REFUNDED)
                .map(Invoice::getGstAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalPending = invoices.stream()
                .filter(i -> i.getPaymentStatus() == PaymentStatus.UNPAID || i.getPaymentStatus() == PaymentStatus.PARTIALLY_PAID)
                .map(Invoice::getBalanceDue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("startDate", range[0]);
        map.put("endDate", range[1]);
        map.put("invoices", invoices);
        map.put("payments", payments);
        map.put("totalBilled", totalBilled);
        map.put("totalCollected", totalCollected);
        map.put("totalGst", totalGst);
        map.put("totalPending", totalPending);
        return map;
    }

    @Override
    public List<Customer> getCustomerReport() {
        return customerRepository.findAll();
    }

    @Override
    public List<Vehicle> getVehicleReport() {
        return vehicleRepository.findAll();
    }

    @Override
    public List<Appointment> getAppointmentReport(LocalDate start, LocalDate end) {
        LocalDate[] range = resolveRange("monthly", start, end);
        return appointmentRepository.findByAppointmentDateBetweenOrderByAppointmentDateDesc(range[0], range[1]);
    }

    @Override
    public List<ServiceJob> getServiceCompletionReport(LocalDate start, LocalDate end, Long categoryId) {
        LocalDate[] range = resolveRange("monthly", start, end);
        if (categoryId != null) {
            return serviceJobRepository.findByServiceStartDateBetweenAndServiceCategory_IdOrderByServiceStartDateDesc(range[0], range[1], categoryId);
        }
        return serviceJobRepository.findByServiceStartDateBetweenOrderByServiceStartDateDesc(range[0], range[1]);
    }

    @Override
    public List<MechanicWorkloadDto> getMechanicPerformanceReport() {
        return mechanicService.getMechanicWorkloads();
    }

    @Override
    public List<SparePart> getInventoryReport() {
        return sparePartRepository.findAllByOrderByNameAsc();
    }

    @Override
    public List<Invoice> getPendingPaymentReport() {
        return invoiceRepository.findByPaymentStatusInOrderByInvoiceDateAsc(
                List.of(PaymentStatus.UNPAID, PaymentStatus.PARTIALLY_PAID));
    }

    @Override
    public byte[] exportReportCsv(String reportType, String period, LocalDate start, LocalDate end, Long categoryId) {
        return switch (reportType != null ? reportType.toLowerCase() : "revenue") {
            case "customers" -> CsvExporter.toCsv(
                    List.of("Customer Code", "Full Name", "Email", "Phone", "City", "State", "Registration Date", "Status"),
                    getCustomerReport().stream().map(c -> java.util.Arrays.<Object>asList(
                            nullSafe(c.getCustomerCode()), nullSafe(c.getUser().getFullName()), nullSafe(c.getUser().getEmail()),
                            nullSafe(c.getUser().getPhone()), nullSafe(c.getCity()), nullSafe(c.getState()),
                            nullSafe(c.getRegistrationDate()), nullSafe(c.getUser().getStatus()))).toList()
            );
            case "vehicles" -> CsvExporter.toCsv(
                    List.of("Reg Number", "Owner", "Brand", "Model", "Year", "Type", "Fuel", "Mileage (km)"),
                    getVehicleReport().stream().map(v -> java.util.Arrays.<Object>asList(
                            nullSafe(v.getRegistrationNumber()), nullSafe(v.getCustomer().getUser().getFullName()), nullSafe(v.getBrand()),
                            nullSafe(v.getModel()), nullSafe(v.getManufacturingYear()), nullSafe(v.getVehicleType()), nullSafe(v.getFuelType()), nullSafe(v.getCurrentMileage()))).toList()
            );
            case "appointments" -> CsvExporter.toCsv(
                    List.of("Code", "Customer", "Vehicle", "Category", "Date", "Slot", "Status"),
                    getAppointmentReport(start, end).stream().map(a -> java.util.Arrays.<Object>asList(
                            nullSafe(a.getAppointmentCode()), nullSafe(a.getCustomer().getUser().getFullName()),
                            nullSafe(a.getVehicle().getRegistrationNumber()), nullSafe(a.getServiceCategory().getName()),
                            nullSafe(a.getAppointmentDate()), nullSafe(a.getTimeSlot()), nullSafe(a.getStatus()))).toList()
            );
            case "services" -> CsvExporter.toCsv(
                    List.of("Service Code", "Customer", "Vehicle", "Category", "Mechanic", "Stage", "Start Date", "Completion Date", "Actual Cost"),
                    getServiceCompletionReport(start, end, categoryId).stream().map(j -> java.util.Arrays.<Object>asList(
                            nullSafe(j.getServiceCode()), nullSafe(j.getCustomer().getUser().getFullName()), nullSafe(j.getVehicle().getRegistrationNumber()),
                            nullSafe(j.getServiceCategory().getName()), j.getAssignedMechanic() != null ? nullSafe(j.getAssignedMechanic().getUser().getFullName()) : "Unassigned",
                            nullSafe(j.getCurrentStage()), nullSafe(j.getServiceStartDate()), nullSafe(j.getActualCompletionDate()), nullSafe(j.getActualCost()))).toList()
            );
            case "mechanics" -> CsvExporter.toCsv(
                    List.of("Code", "Name", "Specialization", "Experience (yrs)", "Availability", "Total Jobs", "Active Jobs", "Completed Jobs"),
                    getMechanicPerformanceReport().stream().map(m -> java.util.Arrays.<Object>asList(
                            nullSafe(m.getMechanic().getMechanicCode()), nullSafe(m.getMechanic().getUser().getFullName()),
                            nullSafe(m.getMechanic().getSpecialization()), nullSafe(m.getMechanic().getExperienceYears()),
                            nullSafe(m.getMechanic().getAvailabilityStatus()), m.getTotalJobs(), m.getActiveJobs(), m.getCompletedJobs())).toList()
            );
            case "inventory" -> CsvExporter.toCsv(
                    List.of("Part Code", "Name", "Category", "Manufacturer", "Purchase Price", "Selling Price", "Available Qty", "Min Stock", "Low Stock"),
                    getInventoryReport().stream().map(p -> java.util.Arrays.<Object>asList(
                            nullSafe(p.getPartCode()), nullSafe(p.getName()), nullSafe(p.getCategory()), nullSafe(p.getManufacturer()),
                            nullSafe(p.getPurchasePrice()), nullSafe(p.getSellingPrice()), nullSafe(p.getAvailableQuantity()), nullSafe(p.getMinStockLevel()), p.isLowStock())).toList()
            );
            case "pending-payments" -> CsvExporter.toCsv(
                    List.of("Invoice #", "Customer", "Vehicle", "Invoice Date", "Due Date", "Grand Total", "Paid", "Balance Due", "Status"),
                    getPendingPaymentReport().stream().map(i -> java.util.Arrays.<Object>asList(
                            nullSafe(i.getInvoiceNumber()), nullSafe(i.getCustomer().getUser().getFullName()), nullSafe(i.getVehicle().getRegistrationNumber()),
                            nullSafe(i.getInvoiceDate()), nullSafe(i.getDueDate()), nullSafe(i.getGrandTotal()), nullSafe(i.getPaidAmount()), nullSafe(i.getBalanceDue()), nullSafe(i.getPaymentStatus()))).toList()
            );
            default -> {
                @SuppressWarnings("unchecked")
                List<Invoice> invoices = (List<Invoice>) getRevenueReport(period, start, end).get("invoices");
                yield CsvExporter.toCsv(
                        List.of("Invoice #", "Date", "Customer", "Vehicle", "Subtotal", "Discount", "Taxable", "GST Rate %", "GST Amt", "Grand Total", "Paid", "Status"),
                        invoices.stream().map(i -> java.util.Arrays.<Object>asList(
                                nullSafe(i.getInvoiceNumber()), nullSafe(i.getInvoiceDate()), nullSafe(i.getCustomer().getUser().getFullName()),
                                nullSafe(i.getVehicle().getRegistrationNumber()), nullSafe(i.getSubtotal()), nullSafe(i.getDiscount()),
                                nullSafe(i.getTaxableAmount()), nullSafe(i.getGstRate()), nullSafe(i.getGstAmount()), nullSafe(i.getGrandTotal()),
                                nullSafe(i.getPaidAmount()), nullSafe(i.getPaymentStatus()))).toList()
                );
            }
        };
    }

    private String nullSafe(Object obj) {
        return obj != null ? obj.toString() : "";
    }
}
