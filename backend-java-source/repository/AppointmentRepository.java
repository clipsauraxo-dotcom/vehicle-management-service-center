package com.vehicle.servicecenter.repository;

import com.vehicle.servicecenter.entity.Appointment;
import com.vehicle.servicecenter.enums.AppointmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {
    Optional<Appointment> findByAppointmentCode(String code);
    long countByAppointmentDate(LocalDate date);
    long countByStatus(AppointmentStatus status);
    long countByCustomer_Id(Long customerId);
    long countByCustomer_IdAndStatus(Long customerId, AppointmentStatus status);
    long countByVehicle_Id(Long vehicleId);
    long countByAssignedMechanic_Id(Long mechanicId);
    long countByAppointmentDateAndTimeSlotAndStatusNotIn(LocalDate date, String timeSlot, Collection<AppointmentStatus> excluded);
    long countByAppointmentDateAndTimeSlotAndStatusNotInAndIdNot(LocalDate date, String timeSlot, Collection<AppointmentStatus> excluded, Long id);
    boolean existsByVehicle_IdAndAppointmentDateAndTimeSlotAndStatusNotIn(Long vehicleId, LocalDate date, String timeSlot, Collection<AppointmentStatus> excluded);
    boolean existsByVehicle_IdAndAppointmentDateAndTimeSlotAndStatusNotInAndIdNot(Long vehicleId, LocalDate date, String timeSlot, Collection<AppointmentStatus> excluded, Long id);
    List<Appointment> findTop5ByOrderByCreatedAtDesc();
    List<Appointment> findByCustomer_IdOrderByAppointmentDateDescCreatedAtDesc(Long customerId);
    List<Appointment> findByAppointmentDateOrderByTimeSlotAsc(LocalDate date);
    List<Appointment> findByAppointmentDateBetweenOrderByAppointmentDateDesc(LocalDate start, LocalDate end);

    @Query("SELECT a FROM Appointment a JOIN a.customer c JOIN c.user u JOIN a.vehicle v WHERE " +
           "(:search IS NULL OR :search = '' OR LOWER(a.appointmentCode) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(v.registrationNumber) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%'))) " +
           "AND (:status IS NULL OR a.status = :status) " +
           "AND (:date IS NULL OR a.appointmentDate = :date) " +
           "AND (:customerId IS NULL OR c.id = :customerId)")
    Page<Appointment> searchAppointments(@Param("search") String search,
                                         @Param("status") AppointmentStatus status,
                                         @Param("date") LocalDate date,
                                         @Param("customerId") Long customerId,
                                         Pageable pageable);

    @Query("SELECT a.status, COUNT(a) FROM Appointment a GROUP BY a.status")
    List<Object[]> countGroupedByStatus();
}
