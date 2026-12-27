package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.dto.VehicleFormDto;
import com.vehicle.servicecenter.entity.Vehicle;
import com.vehicle.servicecenter.enums.FuelType;
import com.vehicle.servicecenter.enums.VehicleType;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.CustomerService;
import com.vehicle.servicecenter.service.ServiceJobService;
import com.vehicle.servicecenter.service.VehicleService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/vehicles")
public class VehicleController {

    private final VehicleService vehicleService;
    private final CustomerService customerService;
    private final ServiceJobService serviceJobService;
    private final SecurityService securityService;

    public VehicleController(VehicleService vehicleService,
                             CustomerService customerService,
                             ServiceJobService serviceJobService,
                             SecurityService securityService) {
        this.vehicleService = vehicleService;
        this.customerService = customerService;
        this.serviceJobService = serviceJobService;
        this.securityService = securityService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String search,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Model model) {
        Long customerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
        Page<Vehicle> vehicles = vehicleService.searchVehicles(search, customerId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        model.addAttribute("vehicles", vehicles);
        model.addAttribute("search", search);
        return "vehicles/list";
    }

    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) Long customerId, Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot register vehicles.");
        }
        VehicleFormDto form = new VehicleFormDto();
        if (customerId != null && securityService.isAdmin()) {
            form.setCustomerId(customerId);
        }
        populateFormOptions(model);
        model.addAttribute("form", form);
        model.addAttribute("editMode", false);
        return "vehicles/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") VehicleFormDto form,
                         BindingResult result,
                         RedirectAttributes ra,
                         Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot register vehicles.");
        }
        if (result.hasErrors()) {
            populateFormOptions(model);
            model.addAttribute("editMode", false);
            return "vehicles/form";
        }
        try {
            Long enforcedCustomerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
            Vehicle v = vehicleService.createVehicle(form, enforcedCustomerId);
            ra.addFlashAttribute("successMessage", "Vehicle " + v.getRegistrationNumber() + " registered successfully.");
            return "redirect:/vehicles/" + v.getId();
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model);
            model.addAttribute("editMode", false);
            return "vehicles/form";
        }
    }

    @GetMapping("/{id}")
    public String view(@PathVariable Long id, Model model) {
        Vehicle v = vehicleService.findById(id);
        if (securityService.isCustomer()) {
            securityService.assertCustomerOwnerOrAdmin(v.getCustomer().getId());
        }
        model.addAttribute("vehicle", v);
        model.addAttribute("serviceHistory", serviceJobService.findByVehicleId(id));
        return "vehicles/detail";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        Vehicle v = vehicleService.findById(id);
        if (securityService.isCustomer()) {
            securityService.assertCustomerOwnerOrAdmin(v.getCustomer().getId());
        } else if (!securityService.isAdmin()) {
            throw new AccessDeniedException("Unauthorized");
        }
        VehicleFormDto form = new VehicleFormDto();
        form.setId(v.getId());
        form.setCustomerId(v.getCustomer().getId());
        form.setRegistrationNumber(v.getRegistrationNumber());
        form.setBrand(v.getBrand());
        form.setModel(v.getModel());
        form.setManufacturingYear(v.getManufacturingYear());
        form.setVehicleType(v.getVehicleType());
        form.setFuelType(v.getFuelType());
        form.setColor(v.getColor());
        form.setCurrentMileage(v.getCurrentMileage());
        form.setChassisNumber(v.getChassisNumber());
        form.setServiceIntervalKm(v.getServiceIntervalKm());
        form.setServiceIntervalMonths(v.getServiceIntervalMonths());

        populateFormOptions(model);
        model.addAttribute("form", form);
        model.addAttribute("editMode", true);
        return "vehicles/form";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("form") VehicleFormDto form,
                         BindingResult result,
                         RedirectAttributes ra,
                         Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot modify customer vehicles.");
        }
        if (result.hasErrors()) {
            populateFormOptions(model);
            model.addAttribute("editMode", true);
            return "vehicles/form";
        }
        try {
            Long enforcedCustomerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
            vehicleService.updateVehicle(id, form, enforcedCustomerId);
            ra.addFlashAttribute("successMessage", "Vehicle details updated.");
            return "redirect:/vehicles/" + id;
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model);
            model.addAttribute("editMode", true);
            return "vehicles/form";
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics cannot delete customer vehicles.");
        }
        try {
            Long enforcedCustomerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
            vehicleService.deleteVehicle(id, enforcedCustomerId);
            ra.addFlashAttribute("successMessage", "Vehicle removed successfully.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/vehicles";
    }

    private void populateFormOptions(Model model) {
        model.addAttribute("vehicleTypes", VehicleType.values());
        model.addAttribute("fuelTypes", FuelType.values());
        if (securityService.isAdmin()) {
            model.addAttribute("customers", customerService.findAll());
        }
    }
}
