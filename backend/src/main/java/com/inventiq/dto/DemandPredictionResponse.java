package com.inventiq.dto;

public record DemandPredictionResponse(
        int predictedDemand,
        int confidence,
        int suggestedStock,
        String trend,
        String rationale,
        boolean aiPowered,
        String source,
        String warning
) {}
