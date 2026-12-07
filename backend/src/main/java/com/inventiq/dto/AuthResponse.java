package com.inventiq.dto;

public record AuthResponse(
        String token,
        UserDto user
) {}
