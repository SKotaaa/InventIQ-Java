package com.inventiq.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ActivityRequest(
        @NotBlank(message = "Type is required")
        @Pattern(
                regexp = "stock_alert|forecast_update|market_report|inventory_change",
                message = "Invalid activity type"
        )
        String type,

        @NotBlank(message = "Title is required")
        @Size(max = 255, message = "Title must be at most 255 characters")
        String title,

        @NotBlank(message = "Description is required")
        String description,

        @Pattern(
                regexp = "info|warning|error|success",
                message = "Invalid severity"
        )
        String severity
) {}
