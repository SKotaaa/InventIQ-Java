package com.inventiq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
class PasswordResetEmailServiceTest {

    @Test
    void sendsResetTokenOnlyThroughConfiguredMailSender() {
        ObjectProvider<JavaMailSender> provider = mock();
        JavaMailSender sender = mock();
        when(provider.getIfAvailable()).thenReturn(sender);
        PasswordResetEmailService service =
                new PasswordResetEmailService(provider, "smtp.example.test", "noreply@example.test", "https://app.example.test");

        assertTrue(service.isConfigured());
        service.sendResetToken("user@example.test", "Test User", "one-time-token");

        var messageCaptor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(messageCaptor.capture());
        SimpleMailMessage message = messageCaptor.getValue();
        assertEquals("noreply@example.test", message.getFrom());
        assertEquals("user@example.test", message.getTo()[0]);
        assertTrue(message.getText().contains("one-time-token"));
        assertTrue(message.getText().contains("https://app.example.test/auth/forgot-password"));
    }

    @Test
    void reportsUnavailableWhenSmtpIsNotConfigured() {
        ObjectProvider<JavaMailSender> provider = mock();
        when(provider.getIfAvailable()).thenReturn(null);
        PasswordResetEmailService service = new PasswordResetEmailService(provider, "", "", "https://app.example.test");

        assertThrows(
                com.inventiq.exception.PasswordResetDeliveryUnavailableException.class,
                () -> service.sendResetToken("user@example.test", "Test User", "one-time-token")
        );
    }
}
