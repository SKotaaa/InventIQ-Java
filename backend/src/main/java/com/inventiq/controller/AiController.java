package com.inventiq.controller;

import com.inventiq.dto.AiInsightResponse;
import com.inventiq.dto.DemandPredictionRequest;
import com.inventiq.dto.DemandPredictionResponse;
import com.inventiq.entity.Product;
import com.inventiq.integration.GeminiIntegrationService;
import com.inventiq.repository.ProductRepository;
import com.inventiq.security.SecurityUtils;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final GeminiIntegrationService geminiIntegrationService;
    private final ProductRepository productRepository;

    public AiController(GeminiIntegrationService geminiIntegrationService, ProductRepository productRepository) {
        this.geminiIntegrationService = geminiIntegrationService;
        this.productRepository = productRepository;
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Boolean>> getStatus() {
        return ResponseEntity.ok(Map.of("geminiConfigured", geminiIntegrationService.isConfigured()));
    }

    @PostMapping("/insights")
    public ResponseEntity<AiInsightResponse> generateInsights() {
        String userId = SecurityUtils.getCurrentUserId();
        List<Product> products = productRepository.findAllByUser_IdOrderByCreatedAtDesc(userId);
        return ResponseEntity.ok(geminiIntegrationService.generateInventoryInsights(userId, products));
    }

    @PostMapping("/predict")
    public ResponseEntity<DemandPredictionResponse> predictDemand(@Valid @RequestBody DemandPredictionRequest request) {
        return ResponseEntity.ok(geminiIntegrationService.predictDemand(SecurityUtils.getCurrentUserId(), request));
    }
}
