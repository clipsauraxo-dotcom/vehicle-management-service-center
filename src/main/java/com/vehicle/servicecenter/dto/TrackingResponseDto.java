package com.vehicle.servicecenter.dto;

import java.math.BigDecimal;
import java.util.List;

public class TrackingResponseDto {
    private String serviceCode;
    private String vehicleRegistration;
    private String vehicleModel;
    private String serviceCategory;
    private String assignedMechanic;
    private String currentStage;
    private String currentStageDisplay;
    private int currentStageOrder;
    private int progressPercent;
    private String serviceStartDate;
    private String expectedDeliveryDate;
    private BigDecimal estimatedCost;
    private String inspectionDetails;
    private String repairDetails;
    private String lastUpdated;
    private String paymentStatus;
    private String paymentStatusDisplay;
    private String paymentStatusBadge;
    private Long invoiceId;
    private List<StageEventDto> stages;
    private List<HistoryItemDto> history;

    public static class StageEventDto {
        private String code;
        private String label;
        private String icon;
        private int order;
        private String state; // completed, current, pending

        public StageEventDto(String code, String label, String icon, int order, String state) {
            this.code = code;
            this.label = label;
            this.icon = icon;
            this.order = order;
            this.state = state;
        }

        public String getCode() { return code; }
        public String getLabel() { return label; }
        public String getIcon() { return icon; }
        public int getOrder() { return order; }
        public String getState() { return state; }
    }

    public static class HistoryItemDto {
        private String stageLabel;
        private String notes;
        private String updatedBy;
        private String changedAt;

        public HistoryItemDto(String stageLabel, String notes, String updatedBy, String changedAt) {
            this.stageLabel = stageLabel;
            this.notes = notes;
            this.updatedBy = updatedBy;
            this.changedAt = changedAt;
        }

        public String getStageLabel() { return stageLabel; }
        public String getNotes() { return notes; }
        public String getUpdatedBy() { return updatedBy; }
        public String getChangedAt() { return changedAt; }
    }

    public String getServiceCode() { return serviceCode; }
    public void setServiceCode(String serviceCode) { this.serviceCode = serviceCode; }
    public String getVehicleRegistration() { return vehicleRegistration; }
    public void setVehicleRegistration(String vehicleRegistration) { this.vehicleRegistration = vehicleRegistration; }
    public String getVehicleModel() { return vehicleModel; }
    public void setVehicleModel(String vehicleModel) { this.vehicleModel = vehicleModel; }
    public String getServiceCategory() { return serviceCategory; }
    public void setServiceCategory(String serviceCategory) { this.serviceCategory = serviceCategory; }
    public String getAssignedMechanic() { return assignedMechanic; }
    public void setAssignedMechanic(String assignedMechanic) { this.assignedMechanic = assignedMechanic; }
    public String getCurrentStage() { return currentStage; }
    public void setCurrentStage(String currentStage) { this.currentStage = currentStage; }
    public String getCurrentStageDisplay() { return currentStageDisplay; }
    public void setCurrentStageDisplay(String currentStageDisplay) { this.currentStageDisplay = currentStageDisplay; }
    public int getCurrentStageOrder() { return currentStageOrder; }
    public void setCurrentStageOrder(int currentStageOrder) { this.currentStageOrder = currentStageOrder; }
    public int getProgressPercent() { return progressPercent; }
    public void setProgressPercent(int progressPercent) { this.progressPercent = progressPercent; }
    public String getServiceStartDate() { return serviceStartDate; }
    public void setServiceStartDate(String serviceStartDate) { this.serviceStartDate = serviceStartDate; }
    public String getExpectedDeliveryDate() { return expectedDeliveryDate; }
    public void setExpectedDeliveryDate(String expectedDeliveryDate) { this.expectedDeliveryDate = expectedDeliveryDate; }
    public BigDecimal getEstimatedCost() { return estimatedCost; }
    public void setEstimatedCost(BigDecimal estimatedCost) { this.estimatedCost = estimatedCost; }
    public String getInspectionDetails() { return inspectionDetails; }
    public void setInspectionDetails(String inspectionDetails) { this.inspectionDetails = inspectionDetails; }
    public String getRepairDetails() { return repairDetails; }
    public void setRepairDetails(String repairDetails) { this.repairDetails = repairDetails; }
    public String getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(String lastUpdated) { this.lastUpdated = lastUpdated; }
    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }
    public String getPaymentStatusDisplay() { return paymentStatusDisplay; }
    public void setPaymentStatusDisplay(String paymentStatusDisplay) { this.paymentStatusDisplay = paymentStatusDisplay; }
    public String getPaymentStatusBadge() { return paymentStatusBadge; }
    public void setPaymentStatusBadge(String paymentStatusBadge) { this.paymentStatusBadge = paymentStatusBadge; }
    public Long getInvoiceId() { return invoiceId; }
    public void setInvoiceId(Long invoiceId) { this.invoiceId = invoiceId; }
    public List<StageEventDto> getStages() { return stages; }
    public void setStages(List<StageEventDto> stages) { this.stages = stages; }
    public List<HistoryItemDto> getHistory() { return history; }
    public void setHistory(List<HistoryItemDto> history) { this.history = history; }
}
