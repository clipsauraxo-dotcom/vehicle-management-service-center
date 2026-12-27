package com.vehicle.servicecenter.service.impl;

import com.vehicle.servicecenter.dto.AppointmentFormDto;
import com.vehicle.servicecenter.entity.*;
import com.vehicle.servicecenter.enums.AppointmentStatus;
import com.vehicle.servicecenter.enums.NotificationType;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.exception.ResourceNotFoundException;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.AppointmentService;
import com.vehicle.servicecenter.service.NotificationService;
import com.vehicle.servicecenter.service.SettingService;
import com.vehicle.servicecenter.util.ReferenceCodeGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Service
public class AppointmentServiceImpl implements AppointmentService {

    private static final Set<AppointmentStatus> INACTIVE_STATUSES = Set.of(AppointmentStatus.CANCELLED, AppointmentStatus.REJECTED);

    private final AppointmentRepository appointmentRepository;
    private final VehicleRepository vehicleRepository;
    private final CustomerRepository customerRepository;
    private final ServiceCategoryRepository serviceCategoryRepository;
    private final MechanicRepository mechanicRepository;
    private final SettingService settingService;
    private final NotificationService notificationService;

    public AppointmentServiceImpl(AppointmentRepository appointmentRepository,
                                  VehicleRepository vehicleRepository,
                                  CustomerRepository customerRepository,
                                  ServiceCategoryRepository serviceCategoryRepository,
                                  MechanicRepository mechanicRepository,
                                  SettingService settingService,
                                  NotificationService notificationService) {
        this.appointmentRepository = appointmentRepository;
        this.vehicleRepository = vehicleRepository;
        this.customerRepository = customerRepository;
        this.serviceCategoryRepository = serviceCategoryRepository;
        this.mechanicRepository = mechanicRepository;
        this.settingService = settingService;
        this.notificationService = notificationService;
    }

    @Override
    public List<String> getAvailableTimeSlots() {
        String raw = settingService.getValue("appointment.time_slots",
                "09:00 AM - 11:00 AM,11:00 AM - 01:00 PM,02:00 PM - 04:00 PM,04:00 PM - 06:00 PM");
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    @Override
    public Page<Appointment> searchAppointments(String search, AppointmentStatus status, LocalDate date, Long customerId, Pageable pageable) {
        return appointmentRepository.searchAppointments(search, status, date, customerId, pageable);
    }

    @Override
    public List<Appointment> findByDate(LocalDate date) {
        return appointmentRepository.findByAppointmentDateOrderByTimeSlotAsc(date);
    }

    @Override
    public Appointment findById(Long id) {
        return appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Appointment not found with ID: " + id));
    }

    private void validateDateAndSlot(LocalDate date, String timeSlot, Long vehicleId, Long excludeId) {
        if (date.isBefore(LocalDate.now())) {
            throw new BusinessException("Appointment date cannot be in the past.");
        }
        if (settingService.isDateUnavailable(date)) {
            throw new BusinessException("The service center is closed on " + date + ". Please select another date.");
        }
        if (!getAvailableTimeSlots().contains(timeSlot)) {
            throw new BusinessException("Selected time slot is invalid.");
        }
        boolean duplicate = excludeId == null
                ? appointmentRepository.existsByVehicle_IdAndAppointmentDateAndTimeSlotAndStatusNotIn(vehicleId, date, timeSlot, INACTIVE_STATUSES)
                : appointmentRepository.existsByVehicle_IdAndAppointmentDateAndTimeSlotAndStatusNotInAndIdNot(vehicleId, date, timeSlot, INACTIVE_STATUSES, excludeId);
        if (duplicate) {
            throw new BusinessException("This vehicle already has an appointment booked on " + date + " for " + timeSlot + ".");
        }
        long slotCount = excludeId == null
                ? appointmentRepository.countByAppointmentDateAndTimeSlotAndStatusNotIn(date, timeSlot, INACTIVE_STATUSES)
                : appointmentRepository.countByAppointmentDateAndTimeSlotAndStatusNotInAndIdNot(date, timeSlot, INACTIVE_STATUSES, excludeId);
        int maxPerSlot = settingService.getMaxAppointmentsPerSlot();
        if (slotCount >= maxPerSlot) {
            throw new BusinessException("Time slot " + timeSlot + " on " + date + " is fully booked (" + maxPerSlot + "/" + maxPerSlot + "). Please pick another slot.");
        }
    }

    @Override
    @Transactional
    public Appointment bookAppointment(AppointmentFormDto dto, Long enforcedCustomerId) {
        Vehicle vehicle = vehicleRepository.findById(dto.getVehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));
        if (enforcedCustomerId != null && !vehicle.getCustomer().getId().equals(enforcedCustomerId)) {
            throw new AccessDeniedException("You can only book appointments for your own vehicles.");
        }
        Customer customer = enforcedCustomerId != null
                ? customerRepository.findById(enforcedCustomerId).orElseThrow(() -> new ResourceNotFoundException("Customer not found"))
                : vehicle.getCustomer();

        validateDateAndSlot(dto.getAppointmentDate(), dto.getTimeSlot(), vehicle.getId(), null);

        ServiceCategory category = serviceCategoryRepository.findById(dto.getServiceCategoryId())
                .orElseThrow(() -> new ResourceNotFoundException("Service category not found"));

        Appointment appt = new Appointment();
        appt.setAppointmentCode(ReferenceCodeGenerator.generate("APT"));
        appt.setCustomer(customer);
        appt.setVehicle(vehicle);
        appt.setServiceCategory(category);
        appt.setAppointmentDate(dto.getAppointmentDate());
        appt.setTimeSlot(dto.getTimeSlot());
        appt.setProblemDescription(dto.getProblemDescription().trim());
        appt.setStatus(AppointmentStatus.PENDING);
        appt = appointmentRepository.save(appt);

        notificationService.notifyAdmins(
                NotificationType.GENERAL,
                "New Appointment Request",
                customer.getUser().getFullName() + " booked " + category.getName() + " for " + vehicle.getRegistrationNumber() + " on " + appt.getAppointmentDate() + " (" + appt.getTimeSlot() + ").",
                "/appointments/" + appt.getId()
        );
        return appt;
    }

    @Override
    @Transactional
    public Appointment approveAppointment(Long id, Long mechanicId, String remarks) {
        Appointment appt = findById(id);
        appt.setStatus(AppointmentStatus.APPROVED);
        if (remarks != null && !remarks.isBlank()) {
            appt.setAdminRemarks(remarks.trim());
        }
        if (mechanicId != null) {
            Mechanic mechanic = mechanicRepository.findById(mechanicId)
                    .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found"));
            appt.setAssignedMechanic(mechanic);
        }
        appt = appointmentRepository.save(appt);

        notificationService.notify(
                appt.getCustomer().getUser(),
                NotificationType.APPOINTMENT_CONFIRMED,
                "Appointment Approved",
                "Your appointment " + appt.getAppointmentCode() + " for " + appt.getVehicle().getRegistrationNumber()
                        + " on " + appt.getAppointmentDate() + " (" + appt.getTimeSlot() + ") has been approved.",
                "/appointments/" + appt.getId(),
                true
        );
        return appt;
    }

    @Override
    @Transactional
    public Appointment rejectAppointment(Long id, String remarks) {
        Appointment appt = findById(id);
        appt.setStatus(AppointmentStatus.REJECTED);
        appt.setAdminRemarks(remarks);
        appt = appointmentRepository.save(appt);

        notificationService.notify(
                appt.getCustomer().getUser(),
                NotificationType.APPOINTMENT_REJECTED,
                "Appointment Rejected",
                "Your appointment " + appt.getAppointmentCode() + " could not be accepted." + (remarks != null && !remarks.isBlank() ? " Reason: " + remarks : ""),
                "/appointments/" + appt.getId(),
                true
        );
        return appt;
    }

    @Override
    @Transactional
    public Appointment rescheduleAppointment(Long id, LocalDate newDate, String newSlot, String remarks) {
        Appointment appt = findById(id);
        validateDateAndSlot(newDate, newSlot, appt.getVehicle().getId(), appt.getId());
        appt.setAppointmentDate(newDate);
        appt.setTimeSlot(newSlot);
        appt.setStatus(AppointmentStatus.RESCHEDULED);
        if (remarks != null && !remarks.isBlank()) {
            appt.setAdminRemarks(remarks.trim());
        }
        appt = appointmentRepository.save(appt);

        notificationService.notify(
                appt.getCustomer().getUser(),
                NotificationType.APPOINTMENT_RESCHEDULED,
                "Appointment Rescheduled",
                "Your appointment " + appt.getAppointmentCode() + " has been rescheduled to " + newDate + " (" + newSlot + ").",
                "/appointments/" + appt.getId(),
                true
        );
        return appt;
    }

    @Override
    @Transactional
    public Appointment cancelAppointment(Long id, Long enforcedCustomerId) {
        Appointment appt = findById(id);
        if (enforcedCustomerId != null && !appt.getCustomer().getId().equals(enforcedCustomerId)) {
            throw new AccessDeniedException("You can only cancel your own appointments.");
        }
        if (appt.getStatus() == AppointmentStatus.COMPLETED) {
            throw new BusinessException("Completed appointments cannot be cancelled.");
        }
        appt.setStatus(AppointmentStatus.CANCELLED);
        return appointmentRepository.save(appt);
    }

    @Override
    @Transactional
    public Appointment assignMechanic(Long id, Long mechanicId) {
        Appointment appt = findById(id);
        Mechanic mechanic = mechanicRepository.findById(mechanicId)
                .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found"));
        appt.setAssignedMechanic(mechanic);
        if (appt.getStatus() == AppointmentStatus.PENDING) {
            appt.setStatus(AppointmentStatus.APPROVED);
        }
        appt = appointmentRepository.save(appt);
        notificationService.notify(
                mechanic.getUser(),
                NotificationType.GENERAL,
                "New Appointment Assigned",
                "You have been assigned appointment " + appt.getAppointmentCode() + " for " + appt.getVehicle().getDisplayName() + ".",
                "/appointments/" + appt.getId(),
                false
        );
        return appt;
    }
}
