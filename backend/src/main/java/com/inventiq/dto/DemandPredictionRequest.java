package com.inventiq.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record DemandPredictionRequest(
        String productId,

        @NotBlank(message = "Product name is required")
        String productName,

        @NotBlank(message = "Category is required")
        String category,

        @NotNull(message = "Current stock is required")
        @Min(value = 0, message = "Current stock cannot be negative")
        Integer currentStock,

        Integer minStock,
        List<Integer> historicalDemand,
        List<SaleDto> recentSales
) {}
