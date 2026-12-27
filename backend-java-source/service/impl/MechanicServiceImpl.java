package com.vehicle.servicecenter.service.impl;

import com.vehicle.servicecenter.dto.MechanicFormDto;
import com.vehicle.servicecenter.dto.MechanicWorkloadDto;
import com.vehicle.servicecenter.entity.Mechanic;
import com.vehicle.servicecenter.entity.Role;
import com.vehicle.servicecenter.entity.User;
import com.vehicle.servicecenter.enums.AccountStatus;
import com.vehicle.servicecenter.enums.AvailabilityStatus;
import com.vehicle.servicecenter.enums.RoleName;
import com.vehicle.servicecenter.enums.ServiceStage;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.exception.DuplicateResourceException;
import com.vehicle.servicecenter.exception.ResourceNotFoundException;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.MechanicService;
import com.vehicle.servicecenter.util.ReferenceCodeGenerator;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Service
public class MechanicServiceImpl implements MechanicService {

    private static final Set<ServiceStage> COMPLETED_STAGES = Set.of(ServiceStage.READY_FOR_DELIVERY, ServiceStage.DELIVERED);

    private final MechanicRepository mechanicRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ServiceJobRepository serviceJobRepository;
    private final AppointmentRepository appointmentRepository;
    private final PasswordEncoder passwordEncoder;

    public MechanicServiceImpl(MechanicRepository mechanicRepository,
                               UserRepository userRepository,
                               RoleRepository roleRepository,
                               ServiceJobRepository serviceJobRepository,
                               AppointmentRepository appointmentRepository,
                               PasswordEncoder passwordEncoder) {
        this.mechanicRepository = mechanicRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.serviceJobRepository = serviceJobRepository;
        this.appointmentRepository = appointmentRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public Page<Mechanic> searchMechanics(String search, AccountStatus status, Pageable pageable) {
        return mechanicRepository.searchMechanics(search, status, pageable);
    }

    @Override
    public List<Mechanic> findActiveMechanics() {
        return mechanicRepository.findByUser_StatusOrderByUser_FullNameAsc(AccountStatus.ACTIVE);
    }

    @Override
    public List<MechanicWorkloadDto> getMechanicWorkloads() {
        return mechanicRepository.findAll().stream()
                .map(m -> new MechanicWorkloadDto(
                        m,
                        serviceJobRepository.countByAssignedMechanic_Id(m.getId()),
                        serviceJobRepository.countByAssignedMechanic_IdAndCurrentStageNotIn(m.getId(), COMPLETED_STAGES),
                        serviceJobRepository.countByAssignedMechanic_IdAndCurrentStageIn(m.getId(), COMPLETED_STAGES)
                ))
                .toList();
    }

    @Override
    public Mechanic findById(Long id) {
        return mechanicRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Mechanic not found with ID: " + id));
    }

    @Override
    @Transactional
    public Mechanic createMechanic(MechanicFormDto dto) {
        String email = dto.getEmail().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("Email already exists: " + email);
        }
        String rawPwd = (dto.getPassword() != null && !dto.getPassword().isBlank()) ? dto.getPassword() : "Mechanic@123";
        if (rawPwd.length() < 6) {
            throw new BusinessException("Password must be at least 6 characters.");
        }

        Role role = roleRepository.findByName(RoleName.ROLE_MECHANIC)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_MECHANIC, "Mechanic role")));

        User user = new User();
        user.setFullName(dto.getFullName().trim());
        user.setEmail(email);
        user.setPhone(dto.getPhone().trim());
        user.setPassword(passwordEncoder.encode(rawPwd));
        user.setRole(role);
        user.setStatus(dto.getStatus() != null ? dto.getStatus() : AccountStatus.ACTIVE);
        user = userRepository.save(user);

        Mechanic m = new Mechanic();
        m.setUser(user);
        m.setMechanicCode(ReferenceCodeGenerator.generateUnique("MEC", user.getId()));
        m.setAddress(dto.getAddress());
        m.setSpecialization(dto.getSpecialization().trim());
        m.setExperienceYears(dto.getExperienceYears() != null ? dto.getExperienceYears() : 0);
        m.setAvailabilityStatus(dto.getAvailabilityStatus() != null ? dto.getAvailabilityStatus() : AvailabilityStatus.AVAILABLE);
        m.setSalary(dto.getSalary() != null ? dto.getSalary() : BigDecimal.ZERO);
        m.setJoiningDate(dto.getJoiningDate() != null ? dto.getJoiningDate() : LocalDate.now());
        return mechanicRepository.save(m);
    }

    @Override
    @Transactional
    public Mechanic updateMechanic(Long id, MechanicFormDto dto) {
        Mechanic m = findById(id);
        User user = m.getUser();
        String newEmail = dto.getEmail().trim().toLowerCase();
        if (!user.getEmail().equalsIgnoreCase(newEmail) && userRepository.existsByEmailIgnoreCase(newEmail)) {
            throw new DuplicateResourceException("Email already exists: " + newEmail);
        }
        user.setFullName(dto.getFullName().trim());
        user.setEmail(newEmail);
        user.setPhone(dto.getPhone().trim());
        if (dto.getStatus() != null) {
            user.setStatus(dto.getStatus());
        }
        if (dto.getPassword() != null && !dto.getPassword().isBlank()) {
            if (dto.getPassword().length() < 6) {
                throw new BusinessException("Password must be at least 6 characters.");
            }
            user.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        userRepository.save(user);

        m.setAddress(dto.getAddress());
        m.setSpecialization(dto.getSpecialization().trim());
        m.setExperienceYears(dto.getExperienceYears() != null ? dto.getExperienceYears() : 0);
        m.setAvailabilityStatus(dto.getAvailabilityStatus() != null ? dto.getAvailabilityStatus() : AvailabilityStatus.AVAILABLE);
        m.setSalary(dto.getSalary() != null ? dto.getSalary() : BigDecimal.ZERO);
        if (dto.getJoiningDate() != null) {
            m.setJoiningDate(dto.getJoiningDate());
        }
        return mechanicRepository.save(m);
    }

    @Override
    @Transactional
    public void updateStatus(Long id, AccountStatus status) {
        Mechanic m = findById(id);
        m.getUser().setStatus(status);
        userRepository.save(m.getUser());
    }

    @Override
    @Transactional
    public void updateAvailability(Long id, AvailabilityStatus availability) {
        Mechanic m = findById(id);
        m.setAvailabilityStatus(availability);
        mechanicRepository.save(m);
    }

    @Override
    @Transactional
    public void deleteMechanic(Long id) {
        Mechanic m = findById(id);
        if (serviceJobRepository.countByAssignedMechanic_Id(id) > 0
                || appointmentRepository.countByAssignedMechanic_Id(id) > 0) {
            throw new BusinessException("Cannot delete mechanic with assigned jobs or appointments. Deactivate the mechanic instead.");
        }
        User user = m.getUser();
        mechanicRepository.delete(m);
        userRepository.delete(user);
    }
}
