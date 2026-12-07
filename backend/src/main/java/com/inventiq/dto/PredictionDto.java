package com.inventiq.dto;

import java.util.List;

public record PredictionDto(
        String id,
        String userId,
        String productId,
        String productName,
        List<HistoricalPointDto> historicalData,
        Integer predictedValue,
        Integer confidence,
        Integer suggestedStock,
        String trend,
        String dataSource,
        String dataQuality,
        boolean aiPowered,
        String aiSummary,
        String createdAt
) {}
