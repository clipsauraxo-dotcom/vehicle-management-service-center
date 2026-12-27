package com.vehicle.servicecenter.controller;

import com.vehicle.servicecenter.repository.ServiceCategoryRepository;
import com.vehicle.servicecenter.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;

@Controller
@RequestMapping("/reports")
public class ReportController {

    private final ReportService reportService;
    private final ServiceCategoryRepository categoryRepository;

    public ReportController(ReportService reportService, ServiceCategoryRepository categoryRepository) {
        this.reportService = reportService;
        this.categoryRepository = categoryRepository;
    }

    @GetMapping
    public String reports(@RequestParam(defaultValue = "revenue") String type,
                          @RequestParam(defaultValue = "monthly") String period,
                          @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate start,
                          @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end,
                          @RequestParam(required = false) Long categoryId,
                          Model model) {
        model.addAttribute("reportType", type);
        model.addAttribute("period", period);
        model.addAttribute("startDate", start);
        model.addAttribute("endDate", end);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("categories", categoryRepository.findAll());

        String normalizedType = type != null ? type.toLowerCase() : "revenue";
        switch (normalizedType) {
            case "customers" -> model.addAttribute("customers", reportService.getCustomerReport());
            case "vehicles" -> model.addAttribute("vehicles", reportService.getVehicleReport());
            case "appointments" -> model.addAttribute("appointments", reportService.getAppointmentReport(start, end));
            case "services" -> model.addAttribute("services", reportService.getServiceCompletionReport(start, end, categoryId));
            case "mechanics" -> model.addAttribute("mechanics", reportService.getMechanicPerformanceReport());
            case "inventory" -> model.addAttribute("parts", reportService.getInventoryReport());
            case "pending-payments" -> model.addAttribute("pendingInvoices", reportService.getPendingPaymentReport());
            default -> {
                normalizedType = "revenue";
                model.addAttribute("revenue", reportService.getRevenueReport(period, start, end));
            }
        }
        model.addAttribute("reportType", normalizedType);
        return "reports/index";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportCsv(@RequestParam(defaultValue = "revenue") String type,
                                            @RequestParam(defaultValue = "monthly") String period,
                                            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate start,
                                            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end,
                                            @RequestParam(required = false) Long categoryId) {
        String safeType = (type != null ? type.toLowerCase().replaceAll("[^a-z0-9-]", "") : "revenue");
        if (safeType.isEmpty()) safeType = "revenue";
        byte[] csv = reportService.exportReportCsv(safeType, period, start, end, categoryId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + safeType + "-report-" + LocalDate.now() + ".csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }
}
