package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.dto.AppointmentFormDto;
import com.vehicle.servicecenter.entity.Appointment;
import com.vehicle.servicecenter.entity.ServiceJob;
import com.vehicle.servicecenter.enums.AppointmentStatus;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.repository.ServiceCategoryRepository;
import com.vehicle.servicecenter.repository.ServiceJobRepository;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.AppointmentService;
import com.vehicle.servicecenter.service.MechanicService;
import com.vehicle.servicecenter.service.ServiceJobService;
import com.vehicle.servicecenter.service.VehicleService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final VehicleService vehicleService;
    private final MechanicService mechanicService;
    private final ServiceCategoryRepository categoryRepository;
    private final ServiceJobService serviceJobService;
    private final ServiceJobRepository serviceJobRepository;
    private final SecurityService securityService;

    public AppointmentController(AppointmentService appointmentService,
                                 VehicleService vehicleService,
                                 MechanicService mechanicService,
                                 ServiceCategoryRepository categoryRepository,
                                 ServiceJobService serviceJobService,
                                 ServiceJobRepository serviceJobRepository,
                                 SecurityService securityService) {
        this.appointmentService = appointmentService;
        this.vehicleService = vehicleService;
        this.mechanicService = mechanicService;
        this.categoryRepository = categoryRepository;
        this.serviceJobService = serviceJobService;
        this.serviceJobRepository = serviceJobRepository;
        this.securityService = securityService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String search,
                       @RequestParam(required = false) AppointmentStatus status,
                       @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics do not have access to customer appointments.");
        }
        Long customerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
        Page<Appointment> appointments = appointmentService.searchAppointments(search, status, date, customerId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "appointmentDate", "createdAt")));
        model.addAttribute("appointments", appointments);
        model.addAttribute("statuses", AppointmentStatus.values());
        model.addAttribute("search", search);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("selectedDate", date);
        model.addAttribute("timeSlots", appointmentService.getAvailableTimeSlots());
        model.addAttribute("mechanics", securityService.isAdmin() ? mechanicService.findActiveMechanics() : null);
        return "appointments/list";
    }

    @GetMapping("/new")
    public String bookForm(@RequestParam(required = false) Long categoryId, Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot book customer appointments.");
        }
        AppointmentFormDto form = new AppointmentFormDto();
        form.setAppointmentDate(LocalDate.now().plusDays(1));
        if (categoryId != null) {
            form.setServiceCategoryId(categoryId);
        }
        populateFormOptions(model);
        model.addAttribute("form", form);
        return "appointments/form";
    }

    @PostMapping
    public String book(@Valid @ModelAttribute("form") AppointmentFormDto form,
                       BindingResult result,
                       RedirectAttributes ra,
                       Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot book customer appointments.");
        }
        if (result.hasErrors()) {
            populateFormOptions(model);
            return "appointments/form";
        }
        try {
            Long enforcedCustomerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
            Appointment a = appointmentService.bookAppointment(form, enforcedCustomerId);
            ra.addFlashAttribute("successMessage", "Appointment " + a.getAppointmentCode() + " booked successfully!");
            return "redirect:/appointments/" + a.getId();
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model);
            return "appointments/form";
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Appointment a = appointmentService.findById(id);
        if (securityService.isCustomer()) {
            securityService.assertCustomerOwnerOrAdmin(a.getCustomer().getId());
        } else if (securityService.isMechanic()) {
            var mech = securityService.getCurrentMechanic();
            if (a.getAssignedMechanic() == null || !a.getAssignedMechanic().getId().equals(mech.getId())) {
                throw new AccessDeniedException("You can only view appointments assigned to you.");
            }
        }
        model.addAttribute("appointment", a);
        model.addAttribute("existingJob", serviceJobRepository.findByAppointment_Id(id).orElse(null));
        model.addAttribute("timeSlots", appointmentService.getAvailableTimeSlots());
        if (securityService.isAdmin()) {
            model.addAttribute("mechanics", mechanicService.findActiveMechanics());
        }
        return "appointments/detail";
    }

    @PostMapping("/{id}/approve")
    public String approve(@PathVariable Long id,
                          @RequestParam(required = false) Long mechanicId,
                          @RequestParam(required = false) String remarks,
                          RedirectAttributes ra) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        appointmentService.approveAppointment(id, mechanicId, remarks);
        ra.addFlashAttribute("successMessage", "Appointment approved.");
        return "redirect:/appointments/" + id;
    }

    @PostMapping("/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam(required = false) String remarks, RedirectAttributes ra) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        appointmentService.rejectAppointment(id, remarks);
        ra.addFlashAttribute("successMessage", "Appointment rejected.");
        return "redirect:/appointments/" + id;
    }

    @PostMapping("/{id}/reschedule")
    public String reschedule(@PathVariable Long id,
                             @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate newDate,
                             @RequestParam String newSlot,
                             @RequestParam(required = false) String remarks,
                             RedirectAttributes ra) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        try {
            appointmentService.rescheduleAppointment(id, newDate, newSlot, remarks);
            ra.addFlashAttribute("successMessage", "Appointment rescheduled to " + newDate + " (" + newSlot + ").");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/appointments/" + id;
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, RedirectAttributes ra) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot cancel customer appointments.");
        }
        try {
            Long enforcedCustomerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
            appointmentService.cancelAppointment(id, enforcedCustomerId);
            ra.addFlashAttribute("successMessage", "Appointment cancelled.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/appointments/" + id;
    }

    @PostMapping("/{id}/start-job")
    public String startJob(@PathVariable Long id,
                           @RequestParam(required = false) Long mechanicId,
                           @RequestParam(required = false) BigDecimal estimatedCost,
                           RedirectAttributes ra) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        try {
            ServiceJob job = serviceJobService.createJobFromAppointment(id, mechanicId, estimatedCost);
            ra.addFlashAttribute("successMessage", "Service job " + job.getServiceCode() + " created.");
            return "redirect:/services/" + job.getId();
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/appointments/" + id;
        }
    }

    private void populateFormOptions(Model model) {
        if (securityService.isCustomer()) {
            model.addAttribute("vehicles", vehicleService.findByCustomerId(securityService.getCurrentCustomer().getId()));
        } else {
            model.addAttribute("vehicles", vehicleService.findAll());
        }
        model.addAttribute("categories", categoryRepository.findByActiveTrueOrderByNameAsc());
        model.addAttribute("timeSlots", appointmentService.getAvailableTimeSlots());
    }
}
