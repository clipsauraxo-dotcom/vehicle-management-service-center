package com.vehicle.servicecenter.repository;

import com.vehicle.servicecenter.entity.ServiceJob;
import com.vehicle.servicecenter.enums.ServiceStage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceJobRepository extends JpaRepository<ServiceJob, Long> {
    Optional<ServiceJob> findByServiceCodeIgnoreCase(String serviceCode);
    Optional<ServiceJob> findByAppointment_Id(Long appointmentId);
    long countByCurrentStageIn(Collection<ServiceStage> stages);
    long countByCurrentStageNotIn(Collection<ServiceStage> stages);
    long countByCustomer_Id(Long customerId);
    long countByVehicle_Id(Long vehicleId);
    long countByAssignedMechanic_Id(Long mechanicId);
    long countByAssignedMechanic_IdAndCurrentStageIn(Long mechanicId, Collection<ServiceStage> stages);
    long countByAssignedMechanic_IdAndCurrentStageNotIn(Long mechanicId, Collection<ServiceStage> stages);
    long countByServiceStartDate(LocalDate date);
    long countByActualCompletionDate(LocalDate date);

    List<ServiceJob> findByCustomer_IdOrderByCreatedAtDesc(Long customerId);
    List<ServiceJob> findByVehicle_IdOrderByServiceStartDateDescCreatedAtDesc(Long vehicleId);
    List<ServiceJob> findByAssignedMechanic_IdOrderByCreatedAtDesc(Long mechanicId);
    List<ServiceJob> findByCurrentStageOrderByUpdatedAtDesc(ServiceStage stage);
    List<ServiceJob> findTop5ByCurrentStageInOrderByUpdatedAtDesc(Collection<ServiceStage> stages);
    List<ServiceJob> findByServiceStartDateBetweenOrderByServiceStartDateDesc(LocalDate start, LocalDate end);
    List<ServiceJob> findByServiceStartDateBetweenAndServiceCategory_IdOrderByServiceStartDateDesc(LocalDate start, LocalDate end, Long categoryId);

    @Query("SELECT j FROM ServiceJob j JOIN j.customer c JOIN c.user u JOIN j.vehicle v WHERE " +
           "(:search IS NULL OR :search = '' OR LOWER(j.serviceCode) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(v.registrationNumber) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "OR LOWER(v.model) LIKE LOWER(CONCAT('%', :search, '%'))) " +
           "AND (:stage IS NULL OR j.currentStage = :stage) " +
           "AND (:customerId IS NULL OR c.id = :customerId) " +
           "AND (:mechanicId IS NULL OR j.assignedMechanic.id = :mechanicId)")
    Page<ServiceJob> searchServiceJobs(@Param("search") String search,
                                       @Param("stage") ServiceStage stage,
                                       @Param("customerId") Long customerId,
                                       @Param("mechanicId") Long mechanicId,
                                       Pageable pageable);

    @Query("SELECT j.serviceCategory.name, COUNT(j) FROM ServiceJob j GROUP BY j.serviceCategory.name ORDER BY COUNT(j) DESC")
    List<Object[]> countGroupedByCategory();
}
