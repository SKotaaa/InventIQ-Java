package com.inventiq.dto;

public record AiInsightResponse(
        String summary,
        String opportunity,
        String risk,
        boolean aiPowered,
        String source,
        String warning
) {}
