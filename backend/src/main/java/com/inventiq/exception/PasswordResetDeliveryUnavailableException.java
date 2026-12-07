package com.inventiq.exception;

public class PasswordResetDeliveryUnavailableException extends RuntimeException {
    public PasswordResetDeliveryUnavailableException() {
        super("Password reset email service is not configured.");
    }
}
