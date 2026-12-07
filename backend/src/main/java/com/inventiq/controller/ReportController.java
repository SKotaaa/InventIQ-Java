package com.inventiq.controller;

import com.inventiq.security.SecurityUtils;
import com.inventiq.service.ReportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/inventory/pdf")
    public ResponseEntity<byte[]> inventoryPdf() {
        return pdfResponse("inventory-report.pdf", reportService.generateInventoryPdf(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/stock-status/pdf")
    public ResponseEntity<byte[]> stockStatusPdf() {
        return pdfResponse("stock-status-report.pdf", reportService.generateStockStatusPdf(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/low-stock/pdf")
    public ResponseEntity<byte[]> lowStockPdf() {
        return pdfResponse("low-stock-report.pdf", reportService.generateLowStockPdf(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/sales/pdf")
    public ResponseEntity<byte[]> salesPdf() {
        return pdfResponse("sales-report.pdf", reportService.generateSalesPdf(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/analytics/pdf")
    public ResponseEntity<byte[]> analyticsPdf() {
        return pdfResponse("analytics-report.pdf", reportService.generateAnalyticsSummaryPdf(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/predictions/{id}/pdf")
    public ResponseEntity<byte[]> predictionPdf(@PathVariable String id) {
        return pdfResponse("forecast-report-" + id + ".pdf",
                reportService.generatePredictionPdf(SecurityUtils.getCurrentUserId(), id));
    }

    @GetMapping("/predictions/{id}/csv")
    public ResponseEntity<byte[]> predictionCsv(@PathVariable String id) {
        byte[] bytes = reportService.generatePredictionCsv(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=forecast-" + id + ".csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(bytes);
    }

    private ResponseEntity<byte[]> pdfResponse(String filename, byte[] bytes) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(MediaType.APPLICATION_PDF)
                .body(bytes);
    }
}
