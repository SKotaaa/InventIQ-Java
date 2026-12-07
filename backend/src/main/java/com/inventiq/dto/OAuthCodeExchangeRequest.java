package com.inventiq.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OAuthCodeExchangeRequest(
        @NotBlank
        @Size(min = 32, max = 128)
        String code
) {}
