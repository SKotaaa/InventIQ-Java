package com.inventiq.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record BulkDeleteRequest(
        @NotEmpty(message = "At least one ID must be provided")
        List<String> ids
) {}
