package com.inventiq.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateRoleRequest(
        @NotBlank(message = "Role is required")
        @Pattern(regexp = "ADMIN|MANAGER|STAFF|MEMBER", message = "Role must be ADMIN, MANAGER, STAFF, or MEMBER")
        String role
) {}
