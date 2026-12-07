package com.inventiq.controller;

import com.inventiq.dto.AuthResponse;
import com.inventiq.dto.ForgotPasswordRequest;
import com.inventiq.dto.LoginRequest;
import com.inventiq.dto.MessageResponse;
import com.inventiq.dto.OAuthCodeExchangeRequest;
import com.inventiq.dto.ResetPasswordRequest;
import com.inventiq.dto.SignupRequest;
import com.inventiq.dto.UserDto;
import com.inventiq.security.JwtAuthenticationFilter;
import com.inventiq.security.SecurityUtils;
import com.inventiq.service.AuthService;
import com.inventiq.service.OAuthLoginCodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final OAuthLoginCodeService oauthLoginCodeService;
    private final String googleClientId;
    private final String googleClientSecret;

    public AuthController(
            AuthService authService,
            OAuthLoginCodeService oauthLoginCodeService,
            @Value("${spring.security.oauth2.client.registration.google.client-id:disabled}") String googleClientId,
            @Value("${spring.security.oauth2.client.registration.google.client-secret:disabled}") String googleClientSecret) {
        this.authService = authService;
        this.oauthLoginCodeService = oauthLoginCodeService;
        this.googleClientId = googleClientId;
        this.googleClientSecret = googleClientSecret;
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(HttpServletRequest request) {
        String token = JwtAuthenticationFilter.extractBearerToken(request);
        return ResponseEntity.ok(authService.logout(token));
    }

    @GetMapping("/me")
    public ResponseEntity<UserDto> me() {
        return ResponseEntity.ok(authService.getCurrentUser(SecurityUtils.getCurrentUserId()));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.forgotPassword(request));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    @GetMapping("/oauth2/status")
    public ResponseEntity<Map<String, Boolean>> oauth2Status() {
        boolean googleEnabled = isConfiguredGoogleCredential(googleClientId)
                && isConfiguredGoogleCredential(googleClientSecret);
        return ResponseEntity.ok(Map.of("googleEnabled", googleEnabled));
    }

    private static boolean isConfiguredGoogleCredential(String value) {
        return value != null
                && !value.isBlank()
                && !"disabled".equalsIgnoreCase(value)
                && !(value.startsWith("<") && value.endsWith(">"));
    }

    @PostMapping("/oauth2/exchange")
    public ResponseEntity<AuthResponse> exchangeOAuthCode(@Valid @RequestBody OAuthCodeExchangeRequest request) {
        return ResponseEntity.ok(oauthLoginCodeService.exchangeCode(request.code()));
    }
}
