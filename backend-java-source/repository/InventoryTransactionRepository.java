package com.vehicle.servicecenter.repository;

import com.vehicle.servicecenter.entity.InventoryTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, Long> {
    List<InventoryTransaction> findBySparePart_IdOrderByTransactionDateDesc(Long partId);
    Page<InventoryTransaction> findAllByOrderByTransactionDateDesc(Pageable pageable);
    long countBySparePart_Id(Long partId);
    void deleteBySparePart_Id(Long partId);
}
