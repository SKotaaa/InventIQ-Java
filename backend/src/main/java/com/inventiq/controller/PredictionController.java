package com.inventiq.controller;

import com.inventiq.dto.DemandPredictionRequest;
import com.inventiq.dto.DemandPredictionResponse;
import com.inventiq.dto.MessageResponse;
import com.inventiq.dto.PredictionDto;
import com.inventiq.security.SecurityUtils;
import com.inventiq.service.PredictionService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/predictions")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @GetMapping
    public ResponseEntity<List<PredictionDto>> getPredictions() {
        return ResponseEntity.ok(predictionService.getPredictions(SecurityUtils.getCurrentUserId()));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<PredictionDto>> uploadPredictionFile(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(predictionService.uploadPredictionData(SecurityUtils.getCurrentUserId(), file));
    }

    @PostMapping("/generate")
    public ResponseEntity<DemandPredictionResponse> generatePrediction(
            @Valid @RequestBody DemandPredictionRequest request) {
        return ResponseEntity.ok(predictionService.generateDemandPrediction(SecurityUtils.getCurrentUserId(), request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<MessageResponse> deletePrediction(@PathVariable String id) {
        predictionService.deleteSingle(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(new MessageResponse("Prediction deleted"));
    }

    @DeleteMapping
    public ResponseEntity<MessageResponse> clearPredictions() {
        predictionService.clearAll(SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok(new MessageResponse("Prediction data cleared"));
    }
}
