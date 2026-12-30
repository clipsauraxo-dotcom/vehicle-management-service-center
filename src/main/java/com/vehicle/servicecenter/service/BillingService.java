package com.vehicle.servicecenter.service;

import com.vehicle.servicecenter.dto.InvoiceFormDto;
import com.vehicle.servicecenter.dto.PaymentFormDto;
import com.vehicle.servicecenter.entity.Invoice;
import com.vehicle.servicecenter.entity.Payment;
import com.vehicle.servicecenter.enums.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface BillingService {
    Page<Invoice> searchInvoices(String search, PaymentStatus status, Long customerId, Pageable pageable);
    Invoice findById(Long id);
    Invoice findByIdWithDetails(Long id);
    Invoice createInvoice(InvoiceFormDto dto);
    Payment recordPayment(Long invoiceId, PaymentFormDto dto);
    Payment recordCustomerPayment(Long invoiceId, PaymentFormDto dto);
    List<Payment> getRecentPayments();
    byte[] generateInvoicePdf(Long invoiceId);
}
