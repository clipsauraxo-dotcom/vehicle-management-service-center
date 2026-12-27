package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.dto.ServiceJobFormDto;
import com.vehicle.servicecenter.dto.ServiceStageUpdateDto;
import com.vehicle.servicecenter.entity.Mechanic;
import com.vehicle.servicecenter.entity.ServiceJob;
import com.vehicle.servicecenter.enums.ServiceStage;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.repository.InvoiceRepository;
import com.vehicle.servicecenter.repository.ServiceCategoryRepository;
import com.vehicle.servicecenter.repository.ServicePartRepository;
import com.vehicle.servicecenter.repository.ServiceStatusHistoryRepository;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.*;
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
@RequestMapping("/services")
public class ServiceJobController {

    private final ServiceJobService serviceJobService;
    private final VehicleService vehicleService;
    private final MechanicService mechanicService;
    private final InventoryService inventoryService;
    private final ServiceCategoryRepository categoryRepository;
    private final ServiceStatusHistoryRepository historyRepository;
    private final ServicePartRepository servicePartRepository;
    private final InvoiceRepository invoiceRepository;
    private final SecurityService securityService;

    public ServiceJobController(ServiceJobService serviceJobService,
                                VehicleService vehicleService,
                                MechanicService mechanicService,
                                InventoryService inventoryService,
                                ServiceCategoryRepository categoryRepository,
                                ServiceStatusHistoryRepository historyRepository,
                                ServicePartRepository servicePartRepository,
                                InvoiceRepository invoiceRepository,
                                SecurityService securityService) {
        this.serviceJobService = serviceJobService;
        this.vehicleService = vehicleService;
        this.mechanicService = mechanicService;
        this.inventoryService = inventoryService;
        this.categoryRepository = categoryRepository;
        this.historyRepository = historyRepository;
        this.servicePartRepository = servicePartRepository;
        this.invoiceRepository = invoiceRepository;
        this.securityService = securityService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String search,
                       @RequestParam(required = false) ServiceStage stage,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Model model) {
        Long customerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
        Long mechanicId = securityService.isMechanic() ? securityService.getCurrentMechanic().getId() : null;
        Page<ServiceJob> jobs = serviceJobService.searchJobs(search, stage, customerId, mechanicId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        model.addAttribute("jobs", jobs);
        model.addAttribute("stages", ServiceStage.values());
        model.addAttribute("search", search);
        model.addAttribute("selectedStage", stage);
        return "services/list";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        model.addAttribute("form", new ServiceJobFormDto());
        model.addAttribute("vehicles", vehicleService.findAll());
        model.addAttribute("mechanics", mechanicService.findActiveMechanics());
        model.addAttribute("categories", categoryRepository.findByActiveTrueOrderByNameAsc());
        return "services/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") ServiceJobFormDto form,
                         BindingResult result,
                         RedirectAttributes ra,
                         Model model) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        if (result.hasErrors()) {
            model.addAttribute("vehicles", vehicleService.findAll());
            model.addAttribute("mechanics", mechanicService.findActiveMechanics());
            model.addAttribute("categories", categoryRepository.findByActiveTrueOrderByNameAsc());
            return "services/form";
        }
        try {
            ServiceJob job = serviceJobService.createJob(form);
            ra.addFlashAttribute("successMessage", "Service job " + job.getServiceCode() + " created successfully.");
            return "redirect:/services/" + job.getId();
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("vehicles", vehicleService.findAll());
            model.addAttribute("mechanics", mechanicService.findActiveMechanics());
            model.addAttribute("categories", categoryRepository.findByActiveTrueOrderByNameAsc());
            return "services/form";
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        ServiceJob job = serviceJobService.findById(id);
        if (securityService.isCustomer()) {
            securityService.assertCustomerOwnerOrAdmin(job.getCustomer().getId());
        } else if (securityService.isMechanic()) {
            Mechanic mech = securityService.getCurrentMechanic();
            if (job.getAssignedMechanic() == null || !job.getAssignedMechanic().getId().equals(mech.getId())) {
                throw new AccessDeniedException("You can only view service jobs assigned to you.");
            }
        }
        ServiceStageUpdateDto stageForm = new ServiceStageUpdateDto();
        stageForm.setStage(job.getCurrentStage());
        stageForm.setInspectionDetails(job.getInspectionDetails());
        stageForm.setRepairDetails(job.getRepairDetails());
        stageForm.setLaborCost(job.getLaborCost());

        model.addAttribute("job", job);
        model.addAttribute("stageForm", stageForm);
        model.addAttribute("stages", ServiceStage.values());
        model.addAttribute("history", historyRepository.findByServiceJob_IdOrderByChangedAtAsc(id));
        model.addAttribute("serviceParts", servicePartRepository.findByServiceJob_IdOrderByAddedAtAsc(id));
        model.addAttribute("partsTotal", serviceJobService.calculatePartsTotal(id));
        model.addAttribute("invoice", invoiceRepository.findByServiceJob_Id(id).orElse(null));
        if (securityService.isAdmin() || securityService.isMechanic()) {
            model.addAttribute("spareParts", inventoryService.findAllParts());
        }
        if (securityService.isAdmin()) {
            model.addAttribute("mechanics", mechanicService.findActiveMechanics());
        }
        return "services/detail";
    }

    @PostMapping("/{id}/assign")
    public String assignMechanic(@PathVariable Long id, @RequestParam Long mechanicId, RedirectAttributes ra) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        serviceJobService.assignMechanic(id, mechanicId);
        ra.addFlashAttribute("successMessage", "Mechanic assigned successfully.");
        return "redirect:/services/" + id;
    }

    @PostMapping("/{id}/stage")
    public String updateStage(@PathVariable Long id,
                              @Valid @ModelAttribute("stageForm") ServiceStageUpdateDto stageForm,
                              BindingResult result,
                              RedirectAttributes ra) {
        if (result.hasErrors()) {
            ra.addFlashAttribute("errorMessage", "Please select a valid service stage and non-negative labor cost.");
            return "redirect:/services/" + id;
        }
        try {
            serviceJobService.updateStage(id, stageForm);
            ra.addFlashAttribute("successMessage", "Service progress updated to " + stageForm.getStage().getDisplayName() + ".");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/services/" + id;
    }

    @PostMapping("/{id}/parts")
    public String addPart(@PathVariable Long id, @RequestParam Long sparePartId, @RequestParam int quantity, RedirectAttributes ra) {
        try {
            serviceJobService.addPartToJob(id, sparePartId, quantity);
            ra.addFlashAttribute("successMessage", "Spare part issued and inventory deducted.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/services/" + id;
    }

    @PostMapping("/{id}/parts/{servicePartId}/remove")
    public String removePart(@PathVariable Long id, @PathVariable Long servicePartId, RedirectAttributes ra) {
        try {
            serviceJobService.removePartFromJob(id, servicePartId);
            ra.addFlashAttribute("successMessage", "Part removed and stock restored to inventory.");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/services/" + id;
    }
}
