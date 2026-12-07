package com.inventiq.dto;

public record UserDto(
        String id,
        String name,
        String email,
        String role,
        String avatar,
        String authProvider,
        boolean passwordResetRequired,
        String createdAt
) {}
