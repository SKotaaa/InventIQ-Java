package com.inventiq.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record ProductRequest(
        @NotBlank(message = "Product name is required")
        @Size(max = 255, message = "Product name must be at most 255 characters")
        String name,

        @Size(max = 100, message = "SKU must be at most 100 characters")
        String sku,

        @NotBlank(message = "Category is required")
        @Size(max = 120, message = "Category must be at most 120 characters")
        String category,

        @NotNull(message = "Current stock is required")
        @Min(value = 0, message = "Current stock cannot be negative")
        Integer currentStock,

        @NotNull(message = "Minimum stock is required")
        @Min(value = 0, message = "Minimum stock cannot be negative")
        Integer minStock,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Price cannot be negative")
        BigDecimal price,

        Integer prediction,
        Integer confidence,
        String trend,
        List<Integer> history,

        @Size(max = 1000, message = "Image URL is too long")
        String image
) {}
