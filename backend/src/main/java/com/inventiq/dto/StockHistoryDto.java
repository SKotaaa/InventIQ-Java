package com.inventiq.dto;

public record StockHistoryDto(
        String id,
        String productId,
        Integer previousStock,
        Integer newStock,
        Integer delta,
        String reason,
        String recordedAt
) {}
