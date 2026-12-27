package com.vehicle.servicecenter.service.impl;

import com.vehicle.servicecenter.dto.SparePartFormDto;
import com.vehicle.servicecenter.entity.InventoryTransaction;
import com.vehicle.servicecenter.entity.SparePart;
import com.vehicle.servicecenter.entity.Supplier;
import com.vehicle.servicecenter.entity.User;
import com.vehicle.servicecenter.enums.NotificationType;
import com.vehicle.servicecenter.enums.TransactionType;
import com.vehicle.servicecenter.exception.BusinessException;
import com.vehicle.servicecenter.exception.DuplicateResourceException;
import com.vehicle.servicecenter.exception.InsufficientStockException;
import com.vehicle.servicecenter.exception.ResourceNotFoundException;
import com.vehicle.servicecenter.repository.*;
import com.vehicle.servicecenter.service.InventoryService;
import com.vehicle.servicecenter.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class InventoryServiceImpl implements InventoryService {

    private final SparePartRepository sparePartRepository;
    private final SupplierRepository supplierRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final ServicePartRepository servicePartRepository;
    private final NotificationService notificationService;

    public InventoryServiceImpl(SparePartRepository sparePartRepository,
                                SupplierRepository supplierRepository,
                                InventoryTransactionRepository transactionRepository,
                                ServicePartRepository servicePartRepository,
                                NotificationService notificationService) {
        this.sparePartRepository = sparePartRepository;
        this.supplierRepository = supplierRepository;
        this.transactionRepository = transactionRepository;
        this.servicePartRepository = servicePartRepository;
        this.notificationService = notificationService;
    }

    @Override
    public Page<SparePart> searchParts(String search, String category, boolean lowStockOnly, Pageable pageable) {
        return sparePartRepository.searchParts(search, category, lowStockOnly, pageable);
    }

    @Override
    public List<SparePart> findAllParts() {
        return sparePartRepository.findAllByOrderByNameAsc();
    }

    @Override
    public List<SparePart> findLowStockParts() {
        return sparePartRepository.findLowStockParts();
    }

    @Override
    public List<String> getDistinctCategories() {
        return sparePartRepository.findDistinctCategories();
    }

    @Override
    public SparePart findPartById(Long id) {
        return sparePartRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Spare part not found with ID: " + id));
    }

    @Override
    @Transactional
    public SparePart createPart(SparePartFormDto dto, User actor) {
        String code = dto.getPartCode().trim().toUpperCase();
        if (sparePartRepository.existsByPartCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Part code already exists: " + code);
        }
        SparePart part = new SparePart();
        part.setPartCode(code);
        mapPartFields(dto, part);
        part.setAvailableQuantity(dto.getAvailableQuantity() != null ? dto.getAvailableQuantity() : 0);
        part = sparePartRepository.save(part);

        if (part.getAvailableQuantity() > 0) {
            recordTx(part, TransactionType.PURCHASE, part.getAvailableQuantity(), part.getPurchasePrice(), "INIT", "Initial stock entry", actor);
        }
        checkAndAlertLowStock(part);
        return part;
    }

    @Override
    @Transactional
    public SparePart updatePart(Long id, SparePartFormDto dto) {
        SparePart part = findPartById(id);
        String code = dto.getPartCode().trim().toUpperCase();
        if (sparePartRepository.existsByPartCodeIgnoreCaseAndIdNot(code, id)) {
            throw new DuplicateResourceException("Part code already used by another spare part: " + code);
        }
        part.setPartCode(code);
        mapPartFields(dto, part);
        // NOTE: Intentionally does NOT overwrite availableQuantity here to prevent double-deduction/drift!
        // Stock changes go exclusively through adjustStock().
        part = sparePartRepository.save(part);
        checkAndAlertLowStock(part);
        return part;
    }

    private void mapPartFields(SparePartFormDto dto, SparePart part) {
        part.setName(dto.getName().trim());
        part.setCategory(dto.getCategory().trim());
        part.setDescription(dto.getDescription());
        part.setManufacturer(dto.getManufacturer());
        part.setPurchasePrice(dto.getPurchasePrice());
        part.setSellingPrice(dto.getSellingPrice());
        part.setMinStockLevel(dto.getMinStockLevel() != null ? dto.getMinStockLevel() : 5);
        if (dto.getSupplierId() != null) {
            Supplier supplier = supplierRepository.findById(dto.getSupplierId())
                    .orElseThrow(() -> new ResourceNotFoundException("Supplier not found"));
            part.setSupplier(supplier);
        } else {
            part.setSupplier(null);
        }
    }

    @Override
    @Transactional
    public void deletePart(Long id) {
        SparePart part = findPartById(id);
        if (servicePartRepository.countBySparePart_Id(id) > 0) {
            throw new BusinessException("Cannot delete spare part that has been used in service jobs.");
        }
        transactionRepository.deleteBySparePart_Id(id);
        sparePartRepository.delete(part);
    }

    @Override
    @Transactional
    public SparePart adjustStock(Long partId, TransactionType type, int quantity, BigDecimal unitPrice,
                                 String referenceCode, String remarks, User actor) {
        if (quantity == 0) {
            throw new BusinessException("Quantity change cannot be zero.");
        }
        SparePart part = findPartById(partId);
        int delta;
        switch (type) {
            case PURCHASE, SERVICE_RETURN -> delta = Math.abs(quantity);
            case SERVICE_ISSUE -> delta = -Math.abs(quantity);
            case ADJUSTMENT -> delta = quantity;
            default -> throw new BusinessException("Unsupported transaction type: " + type);
        }
        int newQty = part.getAvailableQuantity() + delta;
        if (newQty < 0) {
            throw new InsufficientStockException("Insufficient stock for " + part.getName() + ". Available: " + part.getAvailableQuantity() + ", Requested: " + Math.abs(delta));
        }
        part.setAvailableQuantity(newQty);
        part = sparePartRepository.save(part);

        recordTx(part, type, delta, unitPrice != null ? unitPrice : part.getPurchasePrice(), referenceCode, remarks, actor);
        checkAndAlertLowStock(part);
        return part;
    }

    private void recordTx(SparePart part, TransactionType type, int delta, BigDecimal unitPrice,
                          String ref, String remarks, User actor) {
        InventoryTransaction tx = new InventoryTransaction();
        tx.setSparePart(part);
        tx.setTransactionType(type);
        tx.setQuantityChange(delta);
        tx.setStockAfter(part.getAvailableQuantity());
        tx.setUnitPrice(unitPrice);
        tx.setReferenceCode(ref);
        tx.setRemarks(remarks);
        tx.setPerformedBy(actor);
        tx.setTransactionDate(LocalDateTime.now());
        transactionRepository.save(tx);
    }

    private void checkAndAlertLowStock(SparePart part) {
        if (part.isLowStock()) {
            notificationService.notifyAdmins(
                    NotificationType.LOW_STOCK_ALERT,
                    "Low Stock Alert: " + part.getName(),
                    part.getName() + " (" + part.getPartCode() + ") has only " + part.getAvailableQuantity()
                            + " unit(s) left (minimum threshold: " + part.getMinStockLevel() + ").",
                    "/inventory?lowStock=true"
            );
        }
    }

    @Override
    public Page<InventoryTransaction> getTransactions(Pageable pageable) {
        return transactionRepository.findAllByOrderByTransactionDateDesc(pageable);
    }

    @Override
    public List<InventoryTransaction> getPartTransactions(Long partId) {
        return transactionRepository.findBySparePart_IdOrderByTransactionDateDesc(partId);
    }

    @Override
    public List<Supplier> findAllSuppliers() {
        return supplierRepository.findAllByOrderByNameAsc();
    }

    @Override
    @Transactional
    public Supplier saveSupplier(Supplier supplier) {
        return supplierRepository.save(supplier);
    }

    @Override
    @Transactional
    public void deleteSupplier(Long id) {
        supplierRepository.deleteById(id);
    }
}
