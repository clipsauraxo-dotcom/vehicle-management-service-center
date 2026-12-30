package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.entity.Customer;
import com.vehicle.servicecenter.entity.Mechanic;
import com.vehicle.servicecenter.entity.ServiceJob;
import com.vehicle.servicecenter.enums.AppointmentStatus;
import com.vehicle.servicecenter.enums.ServiceStage;
import com.vehicle.servicecenter.repository.AppointmentRepository;
import com.vehicle.servicecenter.repository.InvoiceRepository;
import com.vehicle.servicecenter.repository.ServiceJobRepository;
import com.vehicle.servicecenter.repository.VehicleRepository;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.DashboardService;
import com.vehicle.servicecenter.service.InventoryService;
import com.vehicle.servicecenter.service.ReminderService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;
import java.util.Set;

@Controller
public class DashboardController {

    private static final Set<ServiceStage> COMPLETED = Set.of(ServiceStage.READY_FOR_DELIVERY, ServiceStage.DELIVERED);

    private final DashboardService dashboardService;
    private final InventoryService inventoryService;
    private final ReminderService reminderService;
    private final SecurityService securityService;
    private final ServiceJobRepository serviceJobRepository;
    private final VehicleRepository vehicleRepository;
    private final AppointmentRepository appointmentRepository;
    private final InvoiceRepository invoiceRepository;

    public DashboardController(DashboardService dashboardService,
                               InventoryService inventoryService,
                               ReminderService reminderService,
                               SecurityService securityService,
                               ServiceJobRepository serviceJobRepository,
                               VehicleRepository vehicleRepository,
                               AppointmentRepository appointmentRepository,
                               InvoiceRepository invoiceRepository) {
        this.dashboardService = dashboardService;
        this.inventoryService = inventoryService;
        this.reminderService = reminderService;
        this.securityService = securityService;
        this.serviceJobRepository = serviceJobRepository;
        this.vehicleRepository = vehicleRepository;
        this.appointmentRepository = appointmentRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @GetMapping("/admin/dashboard")
    public String adminDashboard(Model model) {
        List<ServiceJob> readyForDeliveryJobs = serviceJobRepository.findByCurrentStageOrderByUpdatedAtDesc(ServiceStage.READY_FOR_DELIVERY);
        List<ServiceJob> completedServices = dashboardService.getLatestCompletedServices();
        java.util.Map<Long, com.vehicle.servicecenter.entity.Invoice> jobInvoiceMap = new java.util.HashMap<>();
        for (ServiceJob j : readyForDeliveryJobs) {
            invoiceRepository.findByServiceJob_Id(j.getId()).ifPresent(inv -> jobInvoiceMap.put(j.getId(), inv));
        }
        for (ServiceJob j : completedServices) {
            invoiceRepository.findByServiceJob_Id(j.getId()).ifPresent(inv -> jobInvoiceMap.put(j.getId(), inv));
        }
        model.addAttribute("stats", dashboardService.getAdminStats());
        model.addAttribute("readyForDeliveryJobs", readyForDeliveryJobs);
        model.addAttribute("jobInvoiceMap", jobInvoiceMap);
        model.addAttribute("recentCustomers", dashboardService.getRecentCustomers());
        model.addAttribute("recentAppointments", dashboardService.getRecentAppointments());
        model.addAttribute("completedServices", completedServices);
        model.addAttribute("recentInvoices", dashboardService.getRecentInvoices());
        model.addAttribute("lowStockList", inventoryService.findLowStockParts());
        return "dashboard/admin";
    }

    @GetMapping("/mechanic/dashboard")
    public String mechanicDashboard(Model model) {
        Mechanic mechanic = securityService.getCurrentMechanic();
        List<ServiceJob> jobs = serviceJobRepository.findByAssignedMechanic_IdOrderByCreatedAtDesc(mechanic.getId());
        long totalAssigned = jobs.size();
        long pendingJobs = jobs.stream().filter(j -> j.getCurrentStage() == ServiceStage.VEHICLE_RECEIVED || j.getCurrentStage() == ServiceStage.INITIAL_INSPECTION).count();
        long inProgress = jobs.stream().filter(j -> !COMPLETED.contains(j.getCurrentStage()) && j.getCurrentStage() != ServiceStage.VEHICLE_RECEIVED && j.getCurrentStage() != ServiceStage.INITIAL_INSPECTION).count();
        long completed = jobs.stream().filter(j -> COMPLETED.contains(j.getCurrentStage())).count();

        java.util.Map<Long, com.vehicle.servicecenter.entity.Invoice> jobInvoiceMap = new java.util.HashMap<>();
        for (ServiceJob j : jobs) {
            invoiceRepository.findByServiceJob_Id(j.getId()).ifPresent(inv -> jobInvoiceMap.put(j.getId(), inv));
        }

        model.addAttribute("mechanic", mechanic);
        model.addAttribute("totalAssigned", totalAssigned);
        model.addAttribute("pendingJobs", pendingJobs);
        model.addAttribute("inProgressJobs", inProgress);
        model.addAttribute("completedJobs", completed);
        model.addAttribute("jobs", jobs);
        model.addAttribute("jobInvoiceMap", jobInvoiceMap);
        model.addAttribute("stages", java.util.Arrays.stream(ServiceStage.values()).filter(s -> s != ServiceStage.DELIVERED).toList());
        return "dashboard/mechanic";
    }

    @GetMapping("/customer/dashboard")
    public String customerDashboard(Model model) {
        Customer customer = securityService.getCurrentCustomer();
        var vehicles = vehicleRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId());
        var appointments = appointmentRepository.findByCustomer_IdOrderByAppointmentDateDescCreatedAtDesc(customer.getId());
        var jobs = serviceJobRepository.findByCustomer_IdOrderByCreatedAtDesc(customer.getId());
        var invoices = invoiceRepository.findByCustomer_IdOrderByInvoiceDateDescCreatedAtDesc(customer.getId());
        var reminders = reminderService.getCustomerReminders(customer.getId());

        model.addAttribute("customer", customer);
        model.addAttribute("vehicleCount", vehicles.size());
        model.addAttribute("pendingAppointments", appointments.stream().filter(a -> a.getStatus() == AppointmentStatus.PENDING || a.getStatus() == AppointmentStatus.APPROVED).count());
        model.addAttribute("activeServices", jobs.stream().filter(j -> !COMPLETED.contains(j.getCurrentStage())).count());
        model.addAttribute("vehicles", vehicles);
        model.addAttribute("recentAppointments", appointments.stream().limit(5).toList());
        model.addAttribute("activeJobs", jobs.stream().filter(j -> !COMPLETED.contains(j.getCurrentStage())).limit(5).toList());
        model.addAttribute("recentInvoices", invoices.stream().limit(5).toList());
        model.addAttribute("reminders", reminders);
        return "dashboard/customer";
    }
}
