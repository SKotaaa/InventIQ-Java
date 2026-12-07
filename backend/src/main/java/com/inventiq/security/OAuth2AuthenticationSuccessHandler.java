package com.inventiq.security;

import com.inventiq.entity.User;
import com.inventiq.repository.UserRepository;
import com.inventiq.service.OAuthLoginCodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

@Component
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final UserRepository userRepository;
    private final OAuthLoginCodeService oauthLoginCodeService;
    private final String frontendUrl;

    public OAuth2AuthenticationSuccessHandler(
            UserRepository userRepository,
            OAuthLoginCodeService oauthLoginCodeService,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.userRepository = userRepository;
        this.oauthLoginCodeService = oauthLoginCodeService;
        this.frontendUrl = frontendUrl;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException {
        if (!(authentication.getPrincipal() instanceof OidcUser oidcUser)) {
            redirectWithError(request, response, "oauth_failed");
            return;
        }

        String email = oidcUser.getIdToken().getClaimAsString("email");
        Boolean emailVerified = oidcUser.getIdToken().getClaimAsBoolean("email_verified");
        String name = oidcUser.getAttribute("name");
        String picture = oidcUser.getAttribute("picture");

        if (email == null || email.isBlank()) {
            redirectWithError(request, response, "oauth_email_missing");
            return;
        }
        if (!Boolean.TRUE.equals(emailVerified)) {
            redirectWithError(request, response, "oauth_email_unverified");
            return;
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        Optional<User> existingUser = userRepository.findByEmailIgnoreCase(normalizedEmail);
        User user;
        if (existingUser.isPresent()) {
            user = existingUser.get();
            if (!"GOOGLE".equalsIgnoreCase(user.getAuthProvider())) {
                redirectWithError(request, response, "oauth_account_conflict");
                return;
            }
        } else {
            User created = new User();
            created.setEmail(normalizedEmail);
            created.setName(name != null && !name.isBlank() ? name : "InventIQ User");
            created.setRole("MEMBER");
            created.setAuthProvider("GOOGLE");
            created.setAvatar(picture);
            created.setPasswordResetRequired(false);
            try {
                user = userRepository.saveAndFlush(created);
            } catch (DataIntegrityViolationException ex) {
                user = userRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
                if (user == null) {
                    throw ex;
                }
                if (!"GOOGLE".equalsIgnoreCase(user.getAuthProvider())) {
                    redirectWithError(request, response, "oauth_account_conflict");
                    return;
                }
            }
        }

        String code = oauthLoginCodeService.issueCode(user);
        String redirectUrl = frontendUrl + "/auth/oauth-callback#code=" + code;
        getRedirectStrategy().sendRedirect(request, response, redirectUrl);
    }

    private void redirectWithError(HttpServletRequest request, HttpServletResponse response, String error)
            throws IOException {
        String baseUrl = frontendUrl.replaceAll("/+$", "");
        getRedirectStrategy().sendRedirect(
                request, response, baseUrl + "/auth/oauth-callback?error=" + error);
    }
}
