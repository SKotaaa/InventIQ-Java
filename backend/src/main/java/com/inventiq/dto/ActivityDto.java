package com.inventiq.dto;

public record ActivityDto(
        String id,
        String userId,
        String type,
        String title,
        String description,
        String timestamp,
        String severity
) {}
