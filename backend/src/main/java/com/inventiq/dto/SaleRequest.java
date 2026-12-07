package com.inventiq.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record SaleRequest(
        String productId,

        @NotBlank(message = "Date or month label is required")
        String date,

        @NotNull(message = "Actual value is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Actual value cannot be negative")
        BigDecimal actual,

        @NotNull(message = "Predicted value is required")
        @DecimalMin(value = "0.0", inclusive = true, message = "Predicted value cannot be negative")
        BigDecimal predicted
) {}
