package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.entity.ServiceJob;
import com.vehicle.servicecenter.entity.Vehicle;
import com.vehicle.servicecenter.repository.InvoiceRepository;
import com.vehicle.servicecenter.repository.ServiceJobRepository;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.VehicleService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequestMapping("/history")
public class ServiceHistoryController {

    private final ServiceJobRepository serviceJobRepository;
    private final VehicleService vehicleService;
    private final InvoiceRepository invoiceRepository;
    private final SecurityService securityService;

    public ServiceHistoryController(ServiceJobRepository serviceJobRepository,
                                    VehicleService vehicleService,
                                    InvoiceRepository invoiceRepository,
                                    SecurityService securityService) {
        this.serviceJobRepository = serviceJobRepository;
        this.vehicleService = vehicleService;
        this.invoiceRepository = invoiceRepository;
        this.securityService = securityService;
    }

    @GetMapping
    public String history(@RequestParam(required = false) Long vehicleId, Model model) {
        List<Vehicle> vehicles;
        List<ServiceJob> jobs;
        if (securityService.isCustomer()) {
            Long customerId = securityService.getCurrentCustomer().getId();
            vehicles = vehicleService.findByCustomerId(customerId);
            if (vehicleId != null) {
                Vehicle v = vehicleService.findById(vehicleId);
                securityService.assertCustomerOwnerOrAdmin(v.getCustomer().getId());
                jobs = serviceJobRepository.findByVehicle_IdOrderByServiceStartDateDescCreatedAtDesc(vehicleId);
            } else {
                jobs = serviceJobRepository.findByCustomer_IdOrderByCreatedAtDesc(customerId);
            }
        } else if (securityService.isMechanic()) {
            vehicles = List.of();
            jobs = serviceJobRepository.findByAssignedMechanic_IdOrderByCreatedAtDesc(securityService.getCurrentMechanic().getId());
        } else {
            vehicles = vehicleService.findAll();
            jobs = vehicleId != null
                    ? serviceJobRepository.findByVehicle_IdOrderByServiceStartDateDescCreatedAtDesc(vehicleId)
                    : serviceJobRepository.findAll();
        }
        model.addAttribute("vehicles", vehicles);
        model.addAttribute("selectedVehicleId", vehicleId);
        model.addAttribute("jobs", jobs);
        java.util.Map<Long, com.vehicle.servicecenter.entity.Invoice> invoiceMap = new java.util.HashMap<>();
        for (ServiceJob j : jobs) {
            invoiceRepository.findByServiceJob_Id(j.getId())
                    .ifPresent(inv -> invoiceMap.put(j.getId(), inv));
        }
        model.addAttribute("invoiceMap", invoiceMap);
        return "history/index";
    }
}
