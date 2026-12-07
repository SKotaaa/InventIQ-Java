package com.inventiq.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record StockUpdateRequest(
        @NotNull(message = "Current stock is required")
        @Min(value = 0, message = "Stock cannot be negative")
        Integer currentStock,

        @Min(value = 0, message = "Minimum stock cannot be negative")
        Integer minStock,

        @Size(max = 255, message = "Reason must be at most 255 characters")
        String reason
) {}
