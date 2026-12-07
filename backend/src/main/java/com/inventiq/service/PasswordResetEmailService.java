package com.inventiq.service;

import com.inventiq.exception.PasswordResetDeliveryUnavailableException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class PasswordResetEmailService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String fromAddress;
    private final String frontendUrl;

    public PasswordResetEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${app.auth.reset-email-from:}") String fromAddress,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.fromAddress = fromAddress;
        this.frontendUrl = frontendUrl;
    }

    public boolean isConfigured() {
        return StringUtils.hasText(mailHost)
                && StringUtils.hasText(fromAddress)
                && mailSenderProvider.getIfAvailable() != null;
    }

    public void sendResetToken(String email, String name, String rawToken) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!StringUtils.hasText(mailHost) || !StringUtils.hasText(fromAddress) || mailSender == null) {
            throw new PasswordResetDeliveryUnavailableException();
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("InventIQ password reset");
        message.setText("""
                Hello %s,

                Use this password reset token in InventIQ:
                %s

                Open %s/auth/forgot-password and enter the token there.
                The token expires in 30 minutes. If you did not request a reset, ignore this email.
                """.formatted(name, rawToken, frontendUrl));
        try {
            mailSender.send(message);
        } catch (MailException ex) {
            throw new IllegalStateException("Password reset email delivery failed.");
        }
    }

    public String getFrontendUrl() {
        return frontendUrl;
    }
}
