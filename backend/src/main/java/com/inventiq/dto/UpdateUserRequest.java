package com.inventiq.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Size(min = 2, max = 150, message = "Name must be between 2 and 150 characters")
        String name,

        @Email(message = "Valid email address is required")
        String email,

        @Size(max = 1000, message = "Avatar URL is too long")
        String avatar
) {}
