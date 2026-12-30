package com.vehicle.servicecenter.service.impl;

import com.vehicle.servicecenter.dto.ServiceJobFormDto;
import com.vehicle.servicecenter.dto.ServiceStageUpdateDto;
import com.vehicle.servicecenter.dto.TrackingResponseDto;
import com.vehicle.servicecenter.entity.*;
import com.vehicle.servicecenter.enums.*;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.exception.ResourceNotFoundException;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.security.SecurityService;
import com.vehicle.servicecenter.service.InventoryService;
import com.vehicle.servicecenter.service.NotificationService;
import com.vehicle.servicecenter.service.ReminderService;
import com.vehicle.servicecenter.service.ServiceJobService;
import com.vehicle.servicecenter.util.ReferenceCodeGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ServiceJobServiceImpl implements ServiceJobService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private final ServiceJobRepository serviceJobRepository;
    private final ServiceStatusHistoryRepository historyRepository;
    private final ServicePartRepository servicePartRepository;
    private final VehicleRepository vehicleRepository;
    private final AppointmentRepository appointmentRepository;
    private final MechanicRepository mechanicRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final SparePartRepository sparePartRepository;
    private final InvoiceRepository invoiceRepository;
    private final UserRepository userRepository;
    private final InventoryService inventoryService;
    private final NotificationService notificationService;
    private final ReminderService reminderService;
    private final SecurityService securityService;

    public ServiceJobServiceImpl(ServiceJobRepository serviceJobRepository,
                                 ServiceStatusHistoryRepository historyRepository,
                                 ServicePartRepository servicePartRepository,
                                 VehicleRepository vehicleRepository,
                                 AppointmentRepository appointmentRepository,
                                 MechanicRepository mechanicRepository,
                                 ServiceCategoryRepository serviceCategoryRepository,
                                 SparePartRepository sparePartRepository,
                                 InvoiceRepository invoiceRepository,
                                 UserRepository userRepository,
                                 InventoryService inventoryService,
                                 NotificationService notificationService,
                                 ReminderService reminderService,
                                 SecurityService securityService) {
        this.serviceJobRepository = serviceJobRepository;
        this.historyRepository = historyRepository;
        this.servicePartRepository = servicePartRepository;
        this.vehicleRepository = vehicleRepository;
        this.appointmentRepository = appointmentRepository;
        this.mechanicRepository = mechanicRepository;
        this.serviceCategoryRepository = serviceCategoryRepository;
        this.sparePartRepository = sparePartRepository;
        this.invoiceRepository = invoiceRepository;
        this.userRepository = userRepository;
        this.inventoryService = inventoryService;
        this.notificationService = notificationService;
        this.reminderService = reminderService;
        this.securityService = securityService;
    }

    @Override
    public Page<ServiceJob> searchJobs(String search, ServiceStage stage, Long customerId, Long mechanicId, Pageable pageable) {
        return serviceJobRepository.searchServiceJobs(search, stage, customerId, mechanicId, pageable);
    }

    @Override
    public ServiceJob findById(Long id) {
        return serviceJobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Service job not found with ID: " + id));
    }

    @Override
    public ServiceJob findByServiceCode(String serviceCode) {
        return serviceJobRepository.findByServiceCodeIgnoreCase(serviceCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("No service job found with code: " + serviceCode));
    }

    @Override
    public List<ServiceJob> findByVehicleId(Long vehicleId) {
        return serviceJobRepository.findByVehicle_IdOrderByServiceStartDateDescCreatedAtDesc(vehicleId);
    }

    @Override
    @Transactional
    public ServiceJob createJob(ServiceJobFormDto dto) {
        Vehicle vehicle = vehicleRepository.findById(dto.getVehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        ServiceCategory category = serviceCategoryRepository.findById(dto.getServiceCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Service category not found"));

        ServiceJob job = new ServiceJob();
        job.setServiceCode(ReferenceCodeGenerator.generate("SRV"));
        job.setVehicle(vehicle);
        job.setCustomer(vehicle.getCustomer());
        job.setServiceCategory(category);
        job.setProblemDescription(dto.getProblemDescription() != null ? dto.getProblemDescription().trim() : "");
        job.setInspectionDetails(dto.getInspectionDetails());
        job.setRepairDetails(dto.getRepairDetails());
        job.setEstimatedCost(dto.getEstimatedCost() != null ? dto.getEstimatedCost() : category.getBasePrice());
        job.setLaborCost(dto.getLaborCost() != null ? dto.getLaborCost() : category.getBasePrice());
        job.setActualCost(job.getLaborCost());
        job.setOdometerReading(dto.getOdometerReading() != null ? dto.getOdometerReading() : vehicle.getCurrentMileage());
        job.setServiceStartDate(dto.getServiceStartDate() != null ? dto.getServiceStartDate() : LocalDate.now());
        job.setExpectedCompletionDate(dto.getExpectedCompletionDate() != null ? dto.getExpectedCompletionDate() : LocalDate.now().plusDays(1));
        job.setCurrentStage(ServiceStage.VEHICLE_RECEIVED);

        if (dto.getOdometerReading() != null && dto.getOdometerReading() > vehicle.getCurrentMileage()) {
            vehicle.setCurrentMileage(dto.getOdometerReading());
            vehicleRepository.save(vehicle);
        }

        if (dto.getMechanicId() != null) {
            Mechanic mech = mechanicRepository.findById(dto.getMechanicId())
                    .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found"));
            job.setAssignedMechanic(mech);
        }
        if (dto.getAppointmentId() != null) {
            Appointment appt = appointmentRepository.findById(dto.getAppointmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
            if (serviceJobRepository.findByAppointment_Id(appt.getId()).isPresent()) {
                throw new BusinessException("A service job already exists for appointment " + appt.getAppointmentCode());
            }
            job.setAppointment(appt);
            appt.setStatus(AppointmentStatus.APPROVED);
            appointmentRepository.save(appt);
        }

        job = serviceJobRepository.save(job);
        User actor = securityService.getCurrentUserOptional().orElse(null);
        historyRepository.save(new ServiceStatusHistory(job, ServiceStage.VEHICLE_RECEIVED,
                "Vehicle checked in at service bay for " + category.getName() + ".", actor));

        notificationService.notify(
                job.getCustomer().getUser(),
                NotificationType.SERVICE_UPDATE,
                "Service Job Created: " + job.getServiceCode(),
                "Your vehicle " + vehicle.getRegistrationNumber() + " has been checked in. Track live progress anytime using Service ID " + job.getServiceCode() + ".",
                "/tracking?code=" + job.getServiceCode(),
                true
        );

        if (job.getAssignedMechanic() != null) {
            notificationService.notify(
                    job.getAssignedMechanic().getUser(),
                    NotificationType.SERVICE_UPDATE,
                    "New Job Assigned: " + job.getServiceCode(),
                    "Vehicle " + vehicle.getDisplayName() + " has been assigned to you.",
                    "/services/" + job.getId(),
                    false
            );
        }
        return job;
    }

    @Override
    @Transactional
    public ServiceJob createJobFromAppointment(Long appointmentId, Long mechanicId, BigDecimal estimatedCost) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found"));
        ServiceJobFormDto dto = new ServiceJobFormDto();
        dto.setAppointmentId(appt.getId());
        dto.setVehicleId(appt.getVehicle().getId());
        dto.setServiceCategoryId(appt.getServiceCategory().getId());
        dto.setMechanicId(mechanicId != null ? mechanicId : (appt.getAssignedMechanic() != null ? appt.getAssignedMechanic().getId() : null));
        dto.setProblemDescription(appt.getProblemDescription());
        dto.setEstimatedCost(estimatedCost != null ? estimatedCost : appt.getServiceCategory().getBasePrice());
        dto.setLaborCost(appt.getServiceCategory().getBasePrice());
        dto.setServiceStartDate(LocalDate.now());
        dto.setExpectedCompletionDate(LocalDate.now().plusDays(1));
        return createJob(dto);
    }

    @Override
    @Transactional
    public ServiceJob assignMechanic(Long jobId, Long mechanicId) {
        ServiceJob job = findById(jobId);
        Mechanic mech = mechanicRepository.findById(mechanicId)
                .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found"));
        job.setAssignedMechanic(mech);
        job = serviceJobRepository.save(job);
        notificationService.notify(
                mech.getUser(),
                NotificationType.SERVICE_UPDATE,
                "Job Assigned: " + job.getServiceCode(),
                "You have been assigned to service " + job.getVehicle().getDisplayName() + ".",
                "/services/" + job.getId(),
                false
        );
        return job;
    }

    @Override
    @Transactional
    public ServiceJob updateStage(Long jobId, ServiceStageUpdateDto dto) {
        ServiceJob job = findById(jobId);
        User actor = securityService.getCurrentUser();
        if (securityService.isMechanic()) {
            Mechanic currentMech = securityService.getCurrentMechanic();
            if (job.getAssignedMechanic() == null || !job.getAssignedMechanic().getId().equals(currentMech.getId())) {
                throw new AccessDeniedException("You can only update jobs assigned to you.");
            }
            if (job.getCurrentStage() == ServiceStage.DELIVERED) {
                throw new BusinessException("This vehicle is already Paid & Delivered and cannot be modified by a mechanic.");
            }
            if (dto.getStage() == ServiceStage.DELIVERED) {
                throw new BusinessException("Mechanics cannot mark a vehicle as Delivered. Set status to Ready For Delivery so Admin can approve billing and payment.");
            }
        } else if (!securityService.isAdmin()) {
            throw new AccessDeniedException("Only Admin or assigned Mechanic can update service progress.");
        }

        Optional<Invoice> invoiceOpt = invoiceRepository.findByServiceJob_Id(job.getId());
        if (dto.getStage() == ServiceStage.DELIVERED) {
            if (invoiceOpt.isEmpty() || invoiceOpt.get().getPaymentStatus() != PaymentStatus.PAID) {
                String currentPayStatus = invoiceOpt.map(i -> i.getPaymentStatus().getDisplayName()).orElse("Unpaid");
                throw new BusinessException("Vehicle cannot be marked as Delivered until full payment is completed in Billing & Invoices. Current payment status: " + currentPayStatus + ".");
            }
        }

        job.setCurrentStage(dto.getStage());
        if (dto.getInspectionDetails() != null && !dto.getInspectionDetails().isBlank()) {
            job.setInspectionDetails(dto.getInspectionDetails().trim());
        }
        if (dto.getRepairDetails() != null && !dto.getRepairDetails().isBlank()) {
            job.setRepairDetails(dto.getRepairDetails().trim());
        }
        if (dto.getLaborCost() != null) {
            job.setLaborCost(dto.getLaborCost());
        }
        if (dto.getStage() == ServiceStage.READY_FOR_DELIVERY || dto.getStage() == ServiceStage.DELIVERED) {
            if (job.getActualCompletionDate() == null) {
                job.setActualCompletionDate(LocalDate.now());
            }
            if (job.getAppointment() != null) {
                job.getAppointment().setStatus(AppointmentStatus.COMPLETED);
                appointmentRepository.save(job.getAppointment());
            }
        }

        recalculateJobCost(job);
        job = serviceJobRepository.save(job);

        String note = (dto.getNotes() != null && !dto.getNotes().isBlank())
                ? dto.getNotes().trim()
                : (dto.getStage() == ServiceStage.READY_FOR_DELIVERY
                    ? "Marked Ready For Delivery — awaiting Admin approval and customer payment."
                    : "Updated stage to " + dto.getStage().getDisplayName());
        historyRepository.save(new ServiceStatusHistory(job, dto.getStage(), note, actor));

        String paymentLabel = invoiceOpt.map(i -> i.getPaymentStatus().getDisplayName()).orElse("Unpaid");

        NotificationType notifType = dto.getStage() == ServiceStage.READY_FOR_DELIVERY
                ? NotificationType.READY_FOR_DELIVERY
                : NotificationType.SERVICE_UPDATE;
        notificationService.notify(
                job.getCustomer().getUser(),
                notifType,
                dto.getStage() == ServiceStage.READY_FOR_DELIVERY
                        ? "Vehicle Ready for Delivery — Payment Pending"
                        : "Service Update: " + dto.getStage().getDisplayName(),
                dto.getStage() == ServiceStage.READY_FOR_DELIVERY
                        ? "Your vehicle " + job.getVehicle().getRegistrationNumber() + " (" + job.getServiceCode()
                                + ") is Ready for Delivery. Payment Status: " + paymentLabel
                                + ". Complete payment in Billing & Invoices to finalize delivery."
                        : "Your vehicle " + job.getVehicle().getRegistrationNumber() + " (" + job.getServiceCode() + ") is now at stage: "
                                + dto.getStage().getDisplayName() + ". " + note,
                "/tracking?code=" + job.getServiceCode(),
                true
        );

        // Reflect to Admin for delivery approval & payment confirmation when marked Ready for Delivery
        if (dto.getStage() == ServiceStage.READY_FOR_DELIVERY) {
            String adminLink = invoiceOpt.map(i -> "/invoices/" + i.getId()).orElse("/services/" + job.getId());
            for (User adminUser : userRepository.findByRole_Name(RoleName.ROLE_ADMIN)) {
                notificationService.notify(
                        adminUser,
                        NotificationType.READY_FOR_DELIVERY,
                        "Admin Approval Needed: " + job.getServiceCode() + " Ready for Delivery",
                        actor.getFullName() + " marked " + job.getVehicle().getRegistrationNumber() + " (" + job.getServiceCode()
                                + ") as Ready for Delivery. Payment Status: " + paymentLabel
                                + ". Once payment is marked Paid, delivery will complete automatically.",
                        adminLink,
                        false
                );
            }
        }

        if (dto.getStage() == ServiceStage.DELIVERED || dto.getStage() == ServiceStage.READY_FOR_DELIVERY) {
            reminderService.createOrUpdateReminderAfterService(job);
        }
        return job;
    }

    @Override
    @Transactional
    public ServiceJob addPartToJob(Long jobId, Long sparePartId, int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("Quantity must be greater than zero.");
        }
        ServiceJob job = findById(jobId);
        User actor = securityService.getCurrentUser();
        if (securityService.isMechanic()) {
            Mechanic currentMech = securityService.getCurrentMechanic();
            if (job.getAssignedMechanic() == null || !job.getAssignedMechanic().getId().equals(currentMech.getId())) {
                throw new AccessDeniedException("You can only add parts to your assigned jobs.");
            }
        } else if (!securityService.isAdmin()) {
            throw new AccessDeniedException("Unauthorized to modify service parts.");
        }

        SparePart part = sparePartRepository.findById(sparePartId)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found"));

        // Atomically deduct stock and record transaction ONCE for the requested delta
        inventoryService.adjustStock(
                sparePartId,
                TransactionType.SERVICE_ISSUE,
                quantity,
                part.getSellingPrice(),
                job.getServiceCode(),
                "Issued to service job " + job.getServiceCode() + " (" + job.getVehicle().getRegistrationNumber() + ")",
                actor
        );

        Optional<ServicePart> existingOpt = servicePartRepository.findByServiceJob_IdAndSparePart_Id(jobId, sparePartId);
        if (existingOpt.isPresent()) {
            ServicePart sp = existingOpt.get();
            sp.setQuantity(sp.getQuantity() + quantity);
            sp.setTotalPrice(sp.getUnitPrice().multiply(BigDecimal.valueOf(sp.getQuantity())));
            sp.setStockDeducted(true);
            servicePartRepository.save(sp);
        } else {
            ServicePart sp = new ServicePart();
            sp.setServiceJob(job);
            sp.setSparePart(part);
            sp.setQuantity(quantity);
            sp.setUnitPrice(part.getSellingPrice());
            sp.setTotalPrice(part.getSellingPrice().multiply(BigDecimal.valueOf(quantity)));
            sp.setStockDeducted(true);
            servicePartRepository.save(sp);
        }

        recalculateJobCost(job);
        return serviceJobRepository.save(job);
    }

    @Override
    @Transactional
    public ServiceJob removePartFromJob(Long jobId, Long servicePartId) {
        ServiceJob job = findById(jobId);
        User actor = securityService.getCurrentUser();
        if (!securityService.isAdmin()) {
            Mechanic currentMech = securityService.getCurrentMechanicOptional().orElse(null);
            if (currentMech == null || job.getAssignedMechanic() == null || !job.getAssignedMechanic().getId().equals(currentMech.getId())) {
                throw new AccessDeniedException("Unauthorized to remove service parts.");
            }
        }
        ServicePart sp = servicePartRepository.findById(servicePartId)
                .orElseThrow(() -> new ResourceNotFoundException("Service part entry not found"));
        if (!sp.getServiceJob().getId().equals(jobId)) {
            throw new BusinessException("Part does not belong to this service job.");
        }
        if (sp.isStockDeducted()) {
            inventoryService.adjustStock(
                    sp.getSparePart().getId(),
                    TransactionType.SERVICE_RETURN,
                    sp.getQuantity(),
                    sp.getUnitPrice(),
                    job.getServiceCode(),
                    "Returned from service job " + job.getServiceCode(),
                    actor
            );
        }
        servicePartRepository.delete(sp);
        recalculateJobCost(job);
        return serviceJobRepository.save(job);
    }

    @Override
    public BigDecimal calculatePartsTotal(Long jobId) {
        return servicePartRepository.findByServiceJob_IdOrderByAddedAtAsc(jobId).stream()
                .map(ServicePart::getTotalPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    public void recalculateJobCost(ServiceJob job) {
        BigDecimal labor = job.getLaborCost() != null ? job.getLaborCost() : BigDecimal.ZERO;
        BigDecimal partsTotal = calculatePartsTotal(job.getId());
        job.setActualCost(labor.add(partsTotal));
    }

    @Override
    @Transactional(readOnly = true)
    public TrackingResponseDto buildTrackingResponse(String serviceCode) {
        ServiceJob job = findByServiceCode(serviceCode);
        if (securityService.isCustomer()) {
            securityService.assertCustomerOwnerOrAdmin(job.getCustomer().getId());
        } else if (securityService.isMechanic()) {
            Mechanic mech = securityService.getCurrentMechanic();
            if (job.getAssignedMechanic() == null || !job.getAssignedMechanic().getId().equals(mech.getId())) {
                throw new AccessDeniedException("You can only track your assigned jobs.");
            }
        }

        TrackingResponseDto dto = new TrackingResponseDto();
        dto.setServiceCode(job.getServiceCode());
        dto.setVehicleRegistration(job.getVehicle().getRegistrationNumber());
        dto.setVehicleModel(job.getVehicle().getBrand() + " " + job.getVehicle().getModel());
        dto.setServiceCategory(job.getServiceCategory().getName());
        dto.setAssignedMechanic(job.getAssignedMechanic() != null ? job.getAssignedMechanic().getUser().getFullName() : "To be assigned");
        dto.setCurrentStage(job.getCurrentStage().name());
        dto.setCurrentStageDisplay(job.getCurrentStage().getDisplayName());
        dto.setCurrentStageOrder(job.getCurrentStage().getOrder());
        dto.setProgressPercent(job.getCurrentStage().getProgressPercent());
        dto.setServiceStartDate(job.getServiceStartDate() != null ? job.getServiceStartDate().format(DATE_FMT) : "-");
        dto.setExpectedDeliveryDate(job.getExpectedCompletionDate() != null ? job.getExpectedCompletionDate().format(DATE_FMT) : "TBD");
        dto.setEstimatedCost(job.getActualCost() != null && job.getActualCost().compareTo(BigDecimal.ZERO) > 0 ? job.getActualCost() : job.getEstimatedCost());
        dto.setInspectionDetails(job.getInspectionDetails());
        dto.setRepairDetails(job.getRepairDetails());
        dto.setLastUpdated(job.getUpdatedAt() != null ? job.getUpdatedAt().format(DT_FMT) : "-");

        Optional<Invoice> invOpt = invoiceRepository.findByServiceJob_Id(job.getId());
        PaymentStatus payStatus = invOpt.map(Invoice::getPaymentStatus).orElse(PaymentStatus.UNPAID);
        dto.setPaymentStatus(payStatus.name());
        dto.setPaymentStatusDisplay(payStatus.getDisplayName());
        dto.setPaymentStatusBadge(payStatus.getBadgeClass());
        if (!securityService.isMechanic()) {
            dto.setInvoiceId(invOpt.map(Invoice::getId).orElse(null));
        }

        List<TrackingResponseDto.StageEventDto> stages = new ArrayList<>();
        int currentOrder = job.getCurrentStage().getOrder();
        for (ServiceStage s : ServiceStage.values()) {
            String state = s.getOrder() < currentOrder ? "completed"
                    : (s.getOrder() == currentOrder ? "current" : "pending");
            stages.add(new TrackingResponseDto.StageEventDto(s.name(), s.getDisplayName(), s.getIcon(), s.getOrder(), state));
        }
        dto.setStages(stages);

        List<TrackingResponseDto.HistoryItemDto> historyItems = historyRepository.findByServiceJob_IdOrderByChangedAtAsc(job.getId()).stream()
                .map(h -> new TrackingResponseDto.HistoryItemDto(
                        h.getStage().getDisplayName(),
                        h.getNotes(),
                        h.getUpdatedBy() != null ? h.getUpdatedBy().getFullName() : "System",
                        h.getChangedAt().format(DT_FMT)
                )).toList();
        dto.setHistory(historyItems);
        return dto;
    }
}
