package com.vehicle.servicecenter;

import com.vehicle.servicecenter.dto.*;
import com.vehicle.servicecenter.entity.*;
import com.vehicle.servicecenter.enums.*;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.exception.DuplicateResourceException;
import com.vehicle.servicecenter.exception.InsufficientStockException;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class VehicleServiceCenterIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthService authService;
    @Autowired private VehicleService vehicleService;
    @Autowired private AppointmentService appointmentService;
    @Autowired private ServiceJobService serviceJobService;
    @Autowired private InventoryService inventoryService;
    @Autowired private BillingService billingService;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private MechanicRepository mechanicRepository;
    @Autowired private ServiceCategoryRepository categoryRepository;
    @Autowired private SparePartRepository sparePartRepository;
    @Autowired private ServiceJobRepository serviceJobRepository;
    @Autowired private ServiceStatusHistoryRepository historyRepository;
    @Autowired private InvoiceRepository invoiceRepository;

    @Test
    void contextLoadsAndDemoDataSeeded() {
        assertThat(customerRepository.count()).isGreaterThanOrEqualTo(3);
        assertThat(mechanicRepository.count()).isGreaterThanOrEqualTo(2);
        assertThat(sparePartRepository.count()).isGreaterThanOrEqualTo(10);
    }

    @Test
    void registerCustomerAndDuplicateEmailRejected() {
        RegisterCustomerDto dto = new RegisterCustomerDto();
        dto.setFullName("Test Driver");
        dto.setEmail("driver.test@example.com");
        dto.setPhone("+91 90000 12345");
        dto.setAddress("12 Test Street");
        dto.setCity("Mumbai");
        dto.setPassword("Secret123");
        dto.setConfirmPassword("Secret123");

        Customer created = authService.registerCustomer(dto);
        assertThat(created.getId()).isNotNull();
        assertThat(created.getUser().getPassword()).startsWith("$2"); // BCrypt hashed

        assertThatThrownBy(() -> authService.registerCustomer(dto))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void vehicleCrudAndDuplicateRegNumberPrevented() {
        Customer c = customerRepository.findByUser_EmailIgnoreCase("arjun@example.com").orElseThrow();
        VehicleFormDto dto = new VehicleFormDto();
        dto.setCustomerId(c.getId());
        dto.setRegistrationNumber("MH01XY9999");
        dto.setBrand("Kia");
        dto.setModel("Seltos");
        dto.setManufacturingYear(2024);
        dto.setVehicleType(VehicleType.SUV);
        dto.setFuelType(FuelType.PETROL);
        dto.setCurrentMileage(5000);

        Vehicle saved = vehicleService.createVehicle(dto, c.getId());
        assertThat(saved.getRegistrationNumber()).isEqualTo("MH01XY9999");

        // Duplicate reg number must fail
        assertThatThrownBy(() -> vehicleService.createVehicle(dto, c.getId()))
                .isInstanceOf(DuplicateResourceException.class);

        // Cross-customer edit must fail
        Customer other = customerRepository.findByUser_EmailIgnoreCase("priya@example.com").orElseThrow();
        assertThatThrownBy(() -> vehicleService.updateVehicle(saved.getId(), dto, other.getId()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void appointmentBookingAndConflictValidation() {
        Customer c = customerRepository.findByUser_EmailIgnoreCase("arjun@example.com").orElseThrow();
        Vehicle v = vehicleService.findByCustomerId(c.getId()).get(0);
        ServiceCategory cat = categoryRepository.findAll().get(0);

        AppointmentFormDto dto = new AppointmentFormDto();
        dto.setVehicleId(v.getId());
        dto.setServiceCategoryId(cat.getId());
        dto.setAppointmentDate(LocalDate.now().plusDays(5));
        dto.setTimeSlot("09:00 AM - 11:00 AM");
        dto.setProblemDescription("Periodic oil and brake check");

        Appointment booked = appointmentService.bookAppointment(dto, c.getId());
        assertThat(booked.getStatus()).isEqualTo(AppointmentStatus.PENDING);

        // Duplicate vehicle + date + slot must fail
        assertThatThrownBy(() -> appointmentService.bookAppointment(dto, c.getId()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already has an appointment");

        // Past date must fail
        dto.setAppointmentDate(LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> appointmentService.bookAppointment(dto, c.getId()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @WithUserDetails("admin@autocare.com")
    void serviceJobStageUpdateAndInventoryDeductionNoDoubleDeduct() {
        ServiceJob job = serviceJobRepository.findByServiceCodeIgnoreCase("SRV-2601-104").orElseThrow();
        SparePart part = sparePartRepository.findByPartCodeIgnoreCase("SP-FLT-002").orElseThrow();
        int stockBefore = part.getAvailableQuantity();

        // Issue 2 units of oil filter
        serviceJobService.addPartToJob(job.getId(), part.getId(), 2);
        assertThat(inventoryService.findPartById(part.getId()).getAvailableQuantity()).isEqualTo(stockBefore - 2);

        // Editing part metadata must NOT alter/double-deduct stock
        SparePartFormDto editDto = new SparePartFormDto();
        editDto.setPartCode(part.getPartCode());
        editDto.setName(part.getName());
        editDto.setCategory(part.getCategory());
        editDto.setPurchasePrice(part.getPurchasePrice());
        editDto.setSellingPrice(part.getSellingPrice());
        editDto.setAvailableQuantity(999); // ignored on update!
        editDto.setMinStockLevel(part.getMinStockLevel());
        inventoryService.updatePart(part.getId(), editDto);
        assertThat(inventoryService.findPartById(part.getId()).getAvailableQuantity()).isEqualTo(stockBefore - 2);

        // Requesting more than available stock must fail
        assertThatThrownBy(() -> serviceJobService.addPartToJob(job.getId(), part.getId(), 500))
                .isInstanceOf(InsufficientStockException.class);

        // Stage update adds history entry
        int histBefore = historyRepository.findByServiceJob_IdOrderByChangedAtAsc(job.getId()).size();
        ServiceStageUpdateDto stageDto = new ServiceStageUpdateDto();
        stageDto.setStage(ServiceStage.QUALITY_CHECK);
        stageDto.setNotes("Road test passed cleanly.");
        serviceJobService.updateStage(job.getId(), stageDto);
        assertThat(historyRepository.findByServiceJob_IdOrderByChangedAtAsc(job.getId()).size()).isEqualTo(histBefore + 1);
    }

    @Test
    @WithUserDetails("admin@autocare.com")
    void invoiceCalculationGstAndPayments() {
        ServiceJob job = serviceJobRepository.findByServiceCodeIgnoreCase("SRV-2601-103").orElseThrow();
        // job3 has spark plug 1550
        InvoiceFormDto invDto = new InvoiceFormDto();
        invDto.setServiceJobId(job.getId());
        invDto.setLaborCharges(new BigDecimal("3500.00"));
        invDto.setAdditionalCharges(new BigDecimal("450.00"));
        invDto.setDiscount(new BigDecimal("500.00"));
        invDto.setGstRate(new BigDecimal("18.00"));

        Invoice inv = billingService.createInvoice(invDto);
        // Subtotal = 3500 + 1550 + 450 = 5500; Taxable = 5000; GST 18% = 900; Grand Total = 5900
        assertThat(inv.getSubtotal()).isEqualByComparingTo("5500.00");
        assertThat(inv.getTaxableAmount()).isEqualByComparingTo("5000.00");
        assertThat(inv.getGstAmount()).isEqualByComparingTo("900.00");
        assertThat(inv.getGrandTotal()).isEqualByComparingTo("5900.00");
        assertThat(inv.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);

        // Partial payment
        PaymentFormDto p1 = new PaymentFormDto();
        p1.setAmount(new BigDecimal("2000.00"));
        p1.setPaymentMethod(PaymentMethod.UPI);
        billingService.recordPayment(inv.getId(), p1);
        assertThat(billingService.findById(inv.getId()).getPaymentStatus()).isEqualTo(PaymentStatus.PARTIALLY_PAID);

        // Final payment
        PaymentFormDto p2 = new PaymentFormDto();
        p2.setAmount(new BigDecimal("3900.00"));
        p2.setPaymentMethod(PaymentMethod.CARD);
        billingService.recordPayment(inv.getId(), p2);
        assertThat(billingService.findById(inv.getId()).getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(billingService.findById(inv.getId()).getBalanceDue()).isEqualByComparingTo("0.00");

        // PDF bytes generated
        byte[] pdf = billingService.generateInvoicePdf(inv.getId());
        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
    }

    @Test
    @WithUserDetails("admin@autocare.com")
    void adminCanAccessDashboardAndReportsAndCsv() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/api/dashboard/stats")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCustomers").value(3));
        mockMvc.perform(get("/reports/export").param("type", "revenue"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv"));

        // Regression test: invoice detail page must initialize items & payments cleanly without LazyInitializationException
        Long invId = invoiceRepository.findAll().get(0).getId();
        mockMvc.perform(get("/invoices/" + invId)).andExpect(status().isOk());
        mockMvc.perform(get("/invoices/" + invId + "/pdf")).andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"));
    }

    @Test
    @WithUserDetails("arjun@example.com")
    void customerRbacAndTrackingOwnership() throws Exception {
        mockMvc.perform(get("/customer/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/customers")).andExpect(status().isForbidden());
        mockMvc.perform(get("/mechanics")).andExpect(status().isForbidden());
        mockMvc.perform(get("/reports")).andExpect(status().isForbidden());

        // Arjun owns SRV-2601-104
        mockMvc.perform(get("/api/tracking/SRV-2601-104")).andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleRegistration").value("KA03MN7890"));

        // Arjun must NOT track Karthik's job SRV-2601-103
        mockMvc.perform(get("/api/tracking/SRV-2601-103")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("vikram@autocare.com")
    void mechanicRbacRestrictions() throws Exception {
        mockMvc.perform(get("/mechanic/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/inventory")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/invoices")).andExpect(status().isForbidden());
    }

    @Test
    void publicShowcaseReviewsAndContractorsPagesAccessible() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("public-navbar")));
        mockMvc.perform(get("/home")).andExpect(status().isOk());
        mockMvc.perform(get("/reviews")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("public-navbar")));
        mockMvc.perform(get("/contractors")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("public-navbar")));
        // Auth pages must preserve the top navigation bar
        mockMvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("public-navbar")));
        mockMvc.perform(get("/register")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("public-navbar")));
        // Favicon must not 404
        mockMvc.perform(get("/favicon.ico")).andExpect(status().isOk());
    }

    @Test
    void seededReviewsLinkedToServiceCategories() throws Exception {
        ServiceCategory periodic = categoryRepository.findByNameIgnoreCase("Periodic Maintenance").orElseThrow();
        mockMvc.perform(get("/reviews").param("categoryId", periodic.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Clear estimate and smooth live tracking")));
    }

    @Test
    @WithUserDetails("admin@autocare.com")
    void authenticatedMenuLayoutPreservedOnReviewsContractorsAndHistoryWorksWithUnbilledJobs() throws Exception {
        // Switching to Reviews and Contractors while logged in must keep sidebar + topbar + MENU strip
        mockMvc.perform(get("/reviews")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("app-sidebar")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("top-category-strip")));
        mockMvc.perform(get("/contractors")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("app-sidebar")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("top-category-strip")));

        // Regression test: /history must NOT throw NullPointerException when unbilled jobs exist
        mockMvc.perform(get("/history")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("SRV-2601-104")));

        // Category pre-selection on booking form
        ServiceCategory ac = categoryRepository.findByNameIgnoreCase("AC & Cooling Service").orElseThrow();
        mockMvc.perform(get("/appointments/new").param("categoryId", ac.getId().toString()))
                .andExpect(status().isOk());

        // Deleting an unused spare part with initial opening-stock transaction must succeed cleanly
        SparePartFormDto partDto = new SparePartFormDto();
        partDto.setPartCode("SP-TEST-999");
        partDto.setName("Test Cabin Clip");
        partDto.setCategory("Accessories");
        partDto.setPurchasePrice(new BigDecimal("50"));
        partDto.setSellingPrice(new BigDecimal("100"));
        partDto.setAvailableQuantity(10);
        partDto.setMinStockLevel(2);
        SparePart created = inventoryService.createPart(partDto, null);
        inventoryService.deletePart(created.getId());
        assertThat(sparePartRepository.findById(created.getId())).isEmpty();

        // All CSV report types export cleanly without NPE
        for (String t : new String[]{"revenue", "customers", "vehicles", "appointments", "services", "mechanics", "inventory", "pending-payments"}) {
            mockMvc.perform(get("/reports/export").param("type", t))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("text/csv"));
        }
    }

    @Test
    @WithUserDetails("vikram@autocare.com")
    void mechanicMenuLayoutAndStrictRbac() throws Exception {
        // Mechanic attempting to set DELIVERED directly must be rejected
        ServiceJob mechJob = serviceJobRepository.findByServiceCodeIgnoreCase("SRV-2601-103").orElseThrow();
        ServiceStageUpdateDto deliverAttempt = new ServiceStageUpdateDto();
        deliverAttempt.setStage(ServiceStage.DELIVERED);
        assertThatThrownBy(() -> serviceJobService.updateStage(mechJob.getId(), deliverAttempt))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Ready For Delivery");

        // Mechanic CAN update stage to READY_FOR_DELIVERY (reflects to Admin approval queue)
        ServiceStageUpdateDto readyDto = new ServiceStageUpdateDto();
        readyDto.setStage(ServiceStage.READY_FOR_DELIVERY);
        readyDto.setNotes("Repairs done, ready for admin approval & billing.");
        ServiceJob updated = serviceJobService.updateStage(mechJob.getId(), readyDto);
        assertThat(updated.getCurrentStage()).isEqualTo(ServiceStage.READY_FOR_DELIVERY);

        mockMvc.perform(get("/reviews")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("app-sidebar")));
        mockMvc.perform(get("/contractors")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("app-sidebar")));
        mockMvc.perform(get("/history")).andExpect(status().isOk());

        // Mechanic service detail page must NOT offer the DELIVERED option
        mockMvc.perform(get("/services/" + mechJob.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("value=\"DELIVERED\""))));

        // Mechanics must be blocked from appointments list and invoice PDFs
        mockMvc.perform(get("/appointments")).andExpect(status().isForbidden());
        Long invId = invoiceRepository.findAll().get(0).getId();
        mockMvc.perform(get("/invoices/" + invId + "/pdf")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("admin@autocare.com")
    void deliveryBlockedUntilFullPaymentAndAutoDeliveredWhenPaid() throws Exception {
        ServiceJob job = serviceJobRepository.findByServiceCodeIgnoreCase("SRV-2601-103").orElseThrow();

        // Mark Ready For Delivery first
        ServiceStageUpdateDto readyDto = new ServiceStageUpdateDto();
        readyDto.setStage(ServiceStage.READY_FOR_DELIVERY);
        serviceJobService.updateStage(job.getId(), readyDto);

        // Even Admin CANNOT mark DELIVERED while no invoice / unpaid
        ServiceStageUpdateDto deliverDto = new ServiceStageUpdateDto();
        deliverDto.setStage(ServiceStage.DELIVERED);
        assertThatThrownBy(() -> serviceJobService.updateStage(job.getId(), deliverDto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("full payment");

        // Generate Invoice -> starts UNPAID, job stays READY_FOR_DELIVERY
        InvoiceFormDto invDto = new InvoiceFormDto();
        invDto.setServiceJobId(job.getId());
        invDto.setLaborCharges(new BigDecimal("2000.00"));
        invDto.setGstRate(new BigDecimal("18.00"));
        Invoice inv = billingService.createInvoice(invDto);
        assertThat(inv.getPaymentStatus()).isEqualTo(PaymentStatus.UNPAID);
        assertThat(serviceJobRepository.findById(job.getId()).orElseThrow().getCurrentStage())
                .isEqualTo(ServiceStage.READY_FOR_DELIVERY);

        // Partial payment -> PARTIALLY_PAID, still CANNOT deliver
        PaymentFormDto partial = new PaymentFormDto();
        partial.setAmount(new BigDecimal("1000.00"));
        partial.setPaymentMethod(PaymentMethod.UPI);
        billingService.recordPayment(inv.getId(), partial);
        assertThat(billingService.findById(inv.getId()).getPaymentStatus()).isEqualTo(PaymentStatus.PARTIALLY_PAID);
        assertThat(serviceJobRepository.findById(job.getId()).orElseThrow().getCurrentStage())
                .isEqualTo(ServiceStage.READY_FOR_DELIVERY);
        assertThatThrownBy(() -> serviceJobService.updateStage(job.getId(), deliverDto))
                .isInstanceOf(BusinessException.class);

        // Remaining full payment -> automatically becomes PAID & DELIVERED
        PaymentFormDto finalPay = new PaymentFormDto();
        finalPay.setAmount(billingService.findById(inv.getId()).getBalanceDue());
        finalPay.setPaymentMethod(PaymentMethod.CARD);
        billingService.recordPayment(inv.getId(), finalPay);

        assertThat(billingService.findById(inv.getId()).getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(serviceJobRepository.findById(job.getId()).orElseThrow().getCurrentStage())
                .isEqualTo(ServiceStage.DELIVERED);

        // Admin dashboard renders Ready for Delivery queue (with seeded SRV-2601-102) cleanly
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Ready for Delivery")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("SRV-2601-102")));
    }

    @Test
    @WithUserDetails("priya@example.com")
    void customerCanPayOwnInvoiceAndTriggerPaidAndDelivered() {
        // Priya owns SRV-2601-102 / INV-2601-102 (seeded as READY_FOR_DELIVERY with balance due)
        ServiceJob job = serviceJobRepository.findByServiceCodeIgnoreCase("SRV-2601-102").orElseThrow();
        Invoice inv = invoiceRepository.findByServiceJob_Id(job.getId()).orElseThrow();
        assertThat(job.getCurrentStage()).isEqualTo(ServiceStage.READY_FOR_DELIVERY);
        assertThat(inv.getBalanceDue()).isGreaterThan(BigDecimal.ZERO);

        PaymentFormDto payDto = new PaymentFormDto();
        payDto.setAmount(inv.getBalanceDue());
        payDto.setPaymentMethod(PaymentMethod.UPI);
        payDto.setTransactionId("UPI-PRIYA-999");
        billingService.recordCustomerPayment(inv.getId(), payDto);

        assertThat(billingService.findById(inv.getId()).getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(serviceJobRepository.findById(job.getId()).orElseThrow().getCurrentStage())
                .isEqualTo(ServiceStage.DELIVERED);
    }
}
