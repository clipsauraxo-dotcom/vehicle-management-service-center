package com.vehicle.servicecenter.service.impl;

import com.vehicle.servicecenter.dto.InvoiceFormDto;
import com.vehicle.servicecenter.dto.PaymentFormDto;
import com.vehicle.servicecenter.entity.*;
import com.vehicle.servicecenter.enums.NotificationType;
import com.vehicle.servicecenter.enums.PaymentStatus;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.exception.DuplicateResourceException;
import com.vehicle.servicecenter.exception.ResourceNotFoundException;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.BillingService;
import com.vehicle.servicecenter.service.NotificationService;
import com.vehicle.servicecenter.service.SettingService;
import com.vehicle.servicecenter.util.InvoicePdfGenerator;
import com.vehicle.servicecenter.util.ReferenceCodeGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class BillingServiceImpl implements BillingService {

    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ServiceJobRepository serviceJobRepository;
    private final ServicePartRepository servicePartRepository;
    private final SettingService settingService;
    private final NotificationService notificationService;
    private final SecurityService securityService;

    public BillingServiceImpl(InvoiceRepository invoiceRepository,
                              PaymentRepository paymentRepository,
                              ServiceJobRepository serviceJobRepository,
                              ServicePartRepository servicePartRepository,
                              SettingService settingService,
                              NotificationService notificationService,
                              SecurityService securityService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.serviceJobRepository = serviceJobRepository;
        this.servicePartRepository = servicePartRepository;
        this.settingService = settingService;
        this.notificationService = notificationService;
        this.securityService = securityService;
    }

    @Override
    public Page<Invoice> searchInvoices(String search, PaymentStatus status, Long customerId, Pageable pageable) {
        return invoiceRepository.searchInvoices(search, status, customerId, pageable);
    }

    @Override
    public Invoice findById(Long id) {
        if (securityService.isMechanic()) {
            throw new AccessDeniedException("Mechanics do not have access to billing invoices.");
        }
        Invoice invoice = invoiceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found with ID: " + id));
        if (securityService.isCustomer()) {
            securityService.assertCustomerOwnerOrAdmin(invoice.getCustomer().getId());
        }
        return invoice;
    }

    @Override
    @Transactional(readOnly = true)
    public Invoice findByIdWithDetails(Long id) {
        Invoice invoice = findById(id);
        invoice.getItems().size();
        invoice.getPayments().size();
        return invoice;
    }

    @Override
    @Transactional
    public Invoice createInvoice(InvoiceFormDto dto) {
        ServiceJob job = serviceJobRepository.findById(dto.getServiceJobId())
                .orElseThrow(() -> new ResourceNotFoundException("Service job not found"));
        if (invoiceRepository.existsByServiceJob_Id(job.getId())) {
            throw new DuplicateResourceException("An invoice has already been generated for service job " + job.getServiceCode());
        }

        List<ServicePart> parts = servicePartRepository.findByServiceJob_IdOrderByAddedAtAsc(job.getId());
        BigDecimal partsTotal = parts.stream().map(ServicePart::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal labor = dto.getLaborCharges() != null ? dto.getLaborCharges() : job.getLaborCost();
        BigDecimal additional = dto.getAdditionalCharges() != null ? dto.getAdditionalCharges() : BigDecimal.ZERO;
        BigDecimal discount = dto.getDiscount() != null ? dto.getDiscount() : BigDecimal.ZERO;
        BigDecimal gstRate = dto.getGstRate() != null ? dto.getGstRate() : settingService.getDefaultGstRate();

        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber(ReferenceCodeGenerator.generate("INV"));
        invoice.setServiceJob(job);
        invoice.setCustomer(job.getCustomer());
        invoice.setVehicle(job.getVehicle());
        invoice.setInvoiceDate(LocalDate.now());
        invoice.setDueDate(dto.getDueDate() != null ? dto.getDueDate() : LocalDate.now().plusDays(7));
        invoice.setLaborCharges(labor);
        invoice.setSparePartsCharges(partsTotal);
        invoice.setAdditionalCharges(additional);
        invoice.setDiscount(discount);
        invoice.setGstRate(gstRate);
        invoice.setCustomerGstin(dto.getCustomerGstin());
        invoice.setNotes(dto.getNotes());
        invoice.setPaidAmount(BigDecimal.ZERO);
        invoice.setPaymentStatus(PaymentStatus.UNPAID);
        invoice.recalculateTotals();

        // Populate line items
        if (labor.compareTo(BigDecimal.ZERO) > 0) {
            invoice.getItems().add(new InvoiceItem(invoice, "LABOR",
                    "Service & Labor: " + job.getServiceCategory().getName(), "998729", 1, labor));
        }
        for (ServicePart sp : parts) {
            invoice.getItems().add(new InvoiceItem(invoice, "PART",
                    sp.getSparePart().getName() + " (" + sp.getSparePart().getPartCode() + ")", "8708", sp.getQuantity(), sp.getUnitPrice()));
        }
        if (additional.compareTo(BigDecimal.ZERO) > 0) {
            invoice.getItems().add(new InvoiceItem(invoice, "ADDITIONAL",
                    "Consumables / Additional Service Charges", "998729", 1, additional));
        }

        invoice = invoiceRepository.save(invoice);

        // Keep job actual cost synced
        job.setLaborCost(labor);
        job.setActualCost(labor.add(partsTotal).add(additional));
        serviceJobRepository.save(job);

        notificationService.notify(
                invoice.getCustomer().getUser(),
                NotificationType.INVOICE_GENERATED,
                "Invoice Generated: " + invoice.getInvoiceNumber(),
                "Invoice " + invoice.getInvoiceNumber() + " for ₹" + invoice.getGrandTotal()
                        + " (incl. GST " + invoice.getGstRate() + "%) has been generated for " + invoice.getVehicle().getRegistrationNumber() + ".",
                "/invoices/" + invoice.getId(),
                true
        );
        return invoice;
    }

    @Override
    @Transactional
    public Payment recordPayment(Long invoiceId, PaymentFormDto dto) {
        if (!securityService.isAdmin()) {
            throw new AccessDeniedException("Only Admin can record payments.");
        }
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        BigDecimal amount = dto.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("Payment amount must be greater than zero.");
        }

        if (dto.isRefund()) {
            if (amount.compareTo(invoice.getPaidAmount()) > 0) {
                throw new BusinessException("Refund amount cannot exceed total paid amount (₹" + invoice.getPaidAmount() + ").");
            }
            invoice.setPaidAmount(invoice.getPaidAmount().subtract(amount));
            invoice.setPaymentStatus(invoice.getPaidAmount().compareTo(BigDecimal.ZERO) == 0
                    ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_PAID);
        } else {
            BigDecimal balanceDue = invoice.getBalanceDue();
            if (amount.compareTo(balanceDue) > 0) {
                throw new BusinessException("Payment amount (₹" + amount + ") exceeds balance due (₹" + balanceDue + ").");
            }
            invoice.setPaidAmount(invoice.getPaidAmount().add(amount));
            if (invoice.getPaidAmount().compareTo(invoice.getGrandTotal()) >= 0) {
                invoice.setPaymentStatus(PaymentStatus.PAID);
            } else {
                invoice.setPaymentStatus(PaymentStatus.PARTIALLY_PAID);
            }
        }
        invoiceRepository.save(invoice);

        Payment payment = new Payment();
        payment.setPaymentReference(ReferenceCodeGenerator.generate(dto.isRefund() ? "REF" : "PAY"));
        payment.setInvoice(invoice);
        payment.setAmount(amount);
        payment.setPaymentMethod(dto.getPaymentMethod());
        payment.setTransactionId(dto.getTransactionId());
        payment.setRefund(dto.isRefund());
        payment.setNotes(dto.getNotes());
        payment.setRecordedBy(securityService.getCurrentUser());
        payment.setPaymentDate(LocalDateTime.now());
        payment = paymentRepository.save(payment);

        notificationService.notify(
                invoice.getCustomer().getUser(),
                NotificationType.PAYMENT_RECEIVED,
                dto.isRefund() ? "Refund Processed" : "Payment Received",
                (dto.isRefund() ? "Refund of ₹" : "Payment of ₹") + amount + " recorded for invoice " + invoice.getInvoiceNumber()
                        + ". Current status: " + invoice.getPaymentStatus().getDisplayName() + ".",
                "/invoices/" + invoice.getId(),
                true
        );
        return payment;
    }

    @Override
    public List<Payment> getRecentPayments() {
        return paymentRepository.findTop10ByOrderByPaymentDateDesc();
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] generateInvoicePdf(Long invoiceId) {
        Invoice invoice = findById(invoiceId);
        // Trigger lazy initialization within transaction
        invoice.getItems().size();
        invoice.getPayments().size();
        return InvoicePdfGenerator.generateInvoicePdf(invoice, settingService.getCompanyInfo());
    }
}
