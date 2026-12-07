package com.inventiq.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductDto(
        String id,
        String userId,
        String name,
        String sku,
        String category,
        Integer currentStock,
        Integer minStock,
        BigDecimal price,
        String status,
        Integer prediction,
        Integer confidence,
        String trend,
        List<Integer> history,
        String lastUpdated,
        String image,
        String createdAt
) {}
