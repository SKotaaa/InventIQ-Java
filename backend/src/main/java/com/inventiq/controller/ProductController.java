package com.inventiq.controller;

import com.inventiq.dto.BulkDeleteRequest;
import com.inventiq.dto.BulkImportSummaryDto;
import com.inventiq.dto.MessageResponse;
import com.inventiq.dto.ProductDto;
import com.inventiq.dto.ProductRequest;
import com.inventiq.dto.StockHistoryDto;
import com.inventiq.dto.StockUpdateRequest;
import com.inventiq.security.SecurityUtils;
import com.inventiq.service.ProductService;
import com.inventiq.service.SpreadsheetImportExportService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;
    private final SpreadsheetImportExportService spreadsheetService;

    public ProductController(ProductService productService, SpreadsheetImportExportService spreadsheetService) {
        this.productService = productService;
        this.spreadsheetService = spreadsheetService;
    }

    @GetMapping
    public ResponseEntity<List<ProductDto>> getProducts(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false, defaultValue = "createdAt") String sortBy,
            @RequestParam(required = false, defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(productService.getProducts(
                SecurityUtils.getCurrentUserId(), search, category, status, sortBy, sortDir));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductDto> getProduct(@PathVariable String id) {
        return ResponseEntity.ok(productService.getProduct(SecurityUtils.getCurrentUserId(), id));
    }

    @PostMapping
    public ResponseEntity<ProductDto> createProduct(@Valid @RequestBody ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.createProduct(SecurityUtils.getCurrentUserId(), request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductDto> updateProduct(
            @PathVariable String id,
            @Valid @RequestBody ProductRequest request) {
        return ResponseEntity.ok(productService.updateProduct(SecurityUtils.getCurrentUserId(), id, request));
    }

    @PatchMapping("/{id}/stock")
    public ResponseEntity<ProductDto> updateStock(
            @PathVariable String id,
            @Valid @RequestBody StockUpdateRequest request) {
        return ResponseEntity.ok(productService.updateStock(SecurityUtils.getCurrentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deleteProduct(@PathVariable String id) {
        productService.deleteProduct(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(new MessageResponse("Product deleted successfully"));
    }

    @DeleteMapping("/bulk")
    public ResponseEntity<MessageResponse> bulkDelete(@Valid @RequestBody BulkDeleteRequest request) {
        productService.bulkDelete(SecurityUtils.getCurrentUserId(), request.ids());
        return ResponseEntity.ok(new MessageResponse("Selected products deleted successfully"));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<StockHistoryDto>> getStockHistory(@PathVariable String id) {
        return ResponseEntity.ok(productService.getStockHistory(SecurityUtils.getCurrentUserId(), id));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BulkImportSummaryDto> importProducts(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(spreadsheetService.importProducts(SecurityUtils.getCurrentUserId(), file));
    }

    @GetMapping("/export/csv")
    public ResponseEntity<byte[]> exportCsv() {
        byte[] bytes = spreadsheetService.exportProductsToCsv(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=inventory-list.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(bytes);
    }

    @GetMapping("/export/excel")
    public ResponseEntity<byte[]> exportExcel() {
        byte[] bytes = spreadsheetService.exportProductsToExcel(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=inventory-list.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(bytes);
    }
}
