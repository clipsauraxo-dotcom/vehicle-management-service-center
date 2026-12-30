package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.dto.InvoiceFormDto;
import com.vehicle.servicecenter.dto.PaymentFormDto;
import com.vehicle.servicecenter.entity.Invoice;
import com.vehicle.servicecenter.entity.ServiceJob;
import com.vehicle.servicecenter.enums.PaymentMethod;
import com.vehicle.servicecenter.enums.PaymentStatus;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.repository.InvoiceRepository;
import com.vehicle.servicecenter.repository.ServiceJobRepository;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.BillingService;
import com.vehicle.servicecenter.service.ServiceJobService;
import com.vehicle.servicecenter.service.SettingService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/invoices")
public class BillingController {

    private final BillingService billingService;
    private final ServiceJobService serviceJobService;
    private final ServiceJobRepository serviceJobRepository;
    private final InvoiceRepository invoiceRepository;
    private final SettingService settingService;
    private final SecurityService securityService;

    public BillingController(BillingService billingService,
                             ServiceJobService serviceJobService,
                             ServiceJobRepository serviceJobRepository,
                             InvoiceRepository invoiceRepository,
                             SettingService settingService,
                             SecurityService securityService) {
        this.billingService = billingService;
        this.serviceJobService = serviceJobService;
        this.serviceJobRepository = serviceJobRepository;
        this.invoiceRepository = invoiceRepository;
        this.settingService = settingService;
        this.securityService = securityService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String search,
                       @RequestParam(required = false) PaymentStatus status,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "10") int size,
                       Model model) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics do not have access to billing.");
        }
        Long customerId = securityService.isCustomer() ? securityService.getCurrentCustomer().getId() : null;
        Page<Invoice> invoices = billingService.searchInvoices(search, status, customerId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "invoiceDate", "createdAt")));
        model.addAttribute("invoices", invoices);
        model.addAttribute("statuses", PaymentStatus.values());
        model.addAttribute("search", search);
        model.addAttribute("selectedStatus", status);
        if (securityService.isAdmin()) {
            model.addAttribute("pendingTotal", invoiceRepository.sumPendingPayments());
            model.addAttribute("collectedTotal", invoiceRepository.sumTotalRevenueCollected());
        }
        return "billing/list";
    }

    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) Long jobId, Model model) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        InvoiceFormDto form = new InvoiceFormDto();
        form.setGstRate(settingService.getDefaultGstRate());
        if (jobId != null) {
            ServiceJob job = serviceJobService.findById(jobId);
            form.setServiceJobId(job.getId());
            form.setLaborCharges(job.getLaborCost());
            model.addAttribute("selectedJob", job);
            model.addAttribute("partsTotal", serviceJobService.calculatePartsTotal(job.getId()));
        }
        var unbilledJobs = serviceJobRepository.findAll().stream()
                .filter(j -> !invoiceRepository.existsByServiceJob_Id(j.getId()))
                .toList();
        model.addAttribute("form", form);
        model.addAttribute("jobs", unbilledJobs);
        return "billing/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") InvoiceFormDto form,
                         BindingResult result,
                         RedirectAttributes ra,
                         Model model) {
        if (!securityService.isAdmin()) throw new AccessDeniedException("Admin only");
        if (result.hasErrors()) {
            model.addAttribute("jobs", serviceJobRepository.findAll().stream()
                    .filter(j -> !invoiceRepository.existsByServiceJob_Id(j.getId())).toList());
            return "billing/form";
        }
        try {
            Invoice inv = billingService.createInvoice(form);
            ra.addFlashAttribute("successMessage", "Invoice " + inv.getInvoiceNumber() + " generated successfully.");
            return "redirect:/invoices/" + inv.getId();
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("jobs", serviceJobRepository.findAll().stream()
                    .filter(j -> !invoiceRepository.existsByServiceJob_Id(j.getId())).toList());
            return "billing/form";
        }
    }

    @GetMapping("/{id}")
    public String view(@PathVariable Long id, Model model) {
        if (securityService.isMechanic()) throw new AccessDeniedException("Access denied");
        Invoice inv = billingService.findByIdWithDetails(id);
        PaymentFormDto payForm = new PaymentFormDto();
        payForm.setAmount(inv.getBalanceDue());

        model.addAttribute("invoice", inv);
        model.addAttribute("company", settingService.getCompanyInfo());
        model.addAttribute("paymentForm", payForm);
        model.addAttribute("paymentMethods", PaymentMethod.values());
        return "billing/detail";
    }

    @PostMapping("/{id}/payments")
    public String recordPayment(@PathVariable Long id,
                                @Valid @ModelAttribute("paymentForm") PaymentFormDto paymentForm,
                                BindingResult result,
                                RedirectAttributes ra) {
        if (result.hasErrors()) {
            ra.addFlashAttribute("errorMessage", "Please enter a valid payment amount and method.");
            return "redirect:/invoices/" + id;
        }
        try {
            billingService.recordPayment(id, paymentForm);
            Invoice updated = billingService.findById(id);
            if (paymentForm.isRefund()) {
                ra.addFlashAttribute("successMessage", "Refund recorded successfully.");
            } else if (updated.getPaymentStatus() == PaymentStatus.PAID) {
                ra.addFlashAttribute("successMessage", "Full payment recorded! Invoice is now Paid and vehicle status is updated to Paid & Delivered.");
            } else {
                ra.addFlashAttribute("successMessage", "Payment recorded. Remaining balance is still unpaid — vehicle remains Ready For Delivery until paid in full.");
            }
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/invoices/" + id;
    }

    @PostMapping("/{id}/pay")
    public String payInvoiceAsCustomer(@PathVariable Long id,
                                       @Valid @ModelAttribute("paymentForm") PaymentFormDto paymentForm,
                                       BindingResult result,
                                       RedirectAttributes ra) {
        if (result.hasErrors()) {
            ra.addFlashAttribute("errorMessage", "Please enter a valid payment amount and method.");
            return "redirect:/invoices/" + id;
        }
        try {
            paymentForm.setRefund(false);
            billingService.recordCustomerPayment(id, paymentForm);
            Invoice updated = billingService.findById(id);
            if (updated.getPaymentStatus() == PaymentStatus.PAID) {
                ra.addFlashAttribute("successMessage", "Payment completed! Your invoice is now Paid and your vehicle status has been updated to Paid & Delivered.");
            } else {
                ra.addFlashAttribute("successMessage", "Partial payment recorded. Complete the remaining balance to finalize delivery.");
            }
        } catch (BusinessException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/invoices/" + id;
    }

    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> downloadPdf(@PathVariable Long id) {
        if (securityService.isMechanic()) throw new AccessDeniedException("Mechanics do not have access to billing.");
        Invoice inv = billingService.findById(id);
        byte[] pdf = billingService.generateInvoicePdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + inv.getInvoiceNumber() + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
