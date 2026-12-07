package com.inventiq.dto;

public record MessageResponse(
        String message,
        String devResetToken
) {
    public MessageResponse(String message) {
        this(message, null);
    }
}
