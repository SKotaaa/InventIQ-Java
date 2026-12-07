package com.inventiq.service;

import com.inventiq.dto.AuthResponse;
import com.inventiq.dto.ForgotPasswordRequest;
import com.inventiq.dto.LoginRequest;
import com.inventiq.dto.MessageResponse;
import com.inventiq.dto.ResetPasswordRequest;
import com.inventiq.dto.SignupRequest;
import com.inventiq.dto.UserDto;
import com.inventiq.entity.User;
import com.inventiq.exception.BadRequestException;
import com.inventiq.exception.DuplicateResourceException;
import com.inventiq.exception.PasswordResetRequiredException;
import com.inventiq.exception.PasswordResetDeliveryUnavailableException;
import com.inventiq.exception.ResourceNotFoundException;
import com.inventiq.exception.UnauthorizedException;
import com.inventiq.mapper.EntityMapper;
import com.inventiq.repository.UserRepository;
import com.inventiq.security.JwtTokenProvider;
import com.inventiq.security.TokenBlacklistService;
import com.inventiq.util.HashUtils;
import io.jsonwebtoken.Claims;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenBlacklistService tokenBlacklistService;
    private final EntityMapper mapper;
    private final ActivityService activityService;
    private final PasswordResetEmailService passwordResetEmailService;
    private final boolean exposeResetTokenInDev;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            TokenBlacklistService tokenBlacklistService,
            EntityMapper mapper,
            ActivityService activityService,
            PasswordResetEmailService passwordResetEmailService,
            @Value("${app.auth.expose-reset-token-in-dev:false}") boolean exposeResetTokenInDev) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenBlacklistService = tokenBlacklistService;
        this.mapper = mapper;
        this.activityService = activityService;
        this.passwordResetEmailService = passwordResetEmailService;
        this.exposeResetTokenInDev = exposeResetTokenInDev;
    }

    @Transactional
    public AuthResponse signup(SignupRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        User user = new User();
        user.setEmail(email);
        user.setName(request.name().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("MEMBER");
        user.setAuthProvider("LOCAL");
        user.setPasswordResetRequired(false);
        user.setAvatar("https://api.dicebear.com/9.x/initials/svg?seed=" + user.getName().replace(" ", "+"));

        User saved = userRepository.save(user);
        activityService.log(saved, "inventory_change", "Account Created", "Welcome to InventIQ, " + saved.getName() + ".", "success");

        String token = jwtTokenProvider.generateToken(
                saved.getId(), saved.getEmail(), saved.getRole(), saved.getTokenVersion());
        return new AuthResponse(token, mapper.toUserDto(saved));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (user.isPasswordResetRequired() || user.getPasswordHash() == null || user.getPasswordHash().isBlank()) {
            if ("GOOGLE".equalsIgnoreCase(user.getAuthProvider()) && user.getPasswordHash() == null) {
                throw new UnauthorizedException("This account uses Google Sign-In. Please continue with Google or reset your password.");
            }
            throw new PasswordResetRequiredException(
                    "Your account was migrated from Firebase. Please reset your password using Forgot Password to set a new password."
            );
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        String token = jwtTokenProvider.generateToken(
                user.getId(), user.getEmail(), user.getRole(), user.getTokenVersion());
        return new AuthResponse(token, mapper.toUserDto(user));
    }

    public MessageResponse logout(String bearerToken) {
        if (bearerToken != null && !bearerToken.isBlank() && jwtTokenProvider.validateToken(bearerToken)) {
            Claims claims = jwtTokenProvider.parseClaims(bearerToken);
            Instant exp = claims.getExpiration() != null ? claims.getExpiration().toInstant() : Instant.now().plusSeconds(3600);
            tokenBlacklistService.revoke(claims.getId(), exp);
        }
        return new MessageResponse("Logged out successfully");
    }

    @Transactional(readOnly = true)
    public UserDto getCurrentUser(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return mapper.toUserDto(user);
    }

    @Transactional
    public MessageResponse forgotPassword(ForgotPasswordRequest request) {
        if (!exposeResetTokenInDev && !passwordResetEmailService.isConfigured()) {
            throw new PasswordResetDeliveryUnavailableException();
        }
        String email = request.email().trim().toLowerCase();
        var userOpt = userRepository.findByEmailIgnoreCase(email);
        if (userOpt.isEmpty()) {
            // Do not leak whether an email exists in production
            return new MessageResponse("If an account exists for that email, password reset instructions have been generated.");
        }

        User user = userOpt.get();
        String rawToken = HashUtils.generateSecureToken();
        user.setResetTokenHash(HashUtils.sha256(rawToken));
        user.setResetTokenExpiresAt(Instant.now().plus(30, ChronoUnit.MINUTES));
        userRepository.save(user);

        String devToken = exposeResetTokenInDev ? rawToken : null;
        if (!exposeResetTokenInDev) {
            try {
                passwordResetEmailService.sendResetToken(user.getEmail(), user.getName(), rawToken);
            } catch (IllegalStateException ex) {
                throw new com.inventiq.exception.ExternalServiceException("Password reset email delivery failed.");
            }
        }
        return new MessageResponse(
                exposeResetTokenInDev
                        ? "Password reset instructions have been generated. Use the reset token within 30 minutes."
                        : "If an account exists for that email, password reset instructions will be sent.",
                devToken
        );
    }

    @Transactional
    public MessageResponse resetPassword(ResetPasswordRequest request) {
        String tokenHash = HashUtils.sha256(request.token().trim());
        User user = userRepository.findByResetTokenHash(tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

        if (user.getResetTokenExpiresAt() == null || user.getResetTokenExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Password reset token has expired");
        }

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordResetRequired(false);
        user.setResetTokenHash(null);
        user.setResetTokenExpiresAt(null);
        user.setTokenVersion(user.getTokenVersion() + 1);
        if ("FIREBASE_MIGRATED".equalsIgnoreCase(user.getAuthProvider())) {
            user.setAuthProvider("LOCAL");
        }
        userRepository.save(user);

        return new MessageResponse("Password has been reset successfully. You can now sign in.");
    }
}
