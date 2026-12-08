package com.inventiq.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.inventiq.dto.ForgotPasswordRequest;
import com.inventiq.dto.LoginRequest;
import com.inventiq.dto.OAuthCodeExchangeRequest;
import com.inventiq.dto.ResetPasswordRequest;
import com.inventiq.dto.SignupRequest;
import com.inventiq.entity.OAuthLoginCode;
import com.inventiq.entity.User;
import com.inventiq.repository.OAuthLoginCodeRepository;
import com.inventiq.repository.TokenRevocationRepository;
import com.inventiq.repository.UserRepository;
import com.inventiq.security.JwtTokenProvider;
import com.inventiq.security.OAuth2AuthenticationFailureHandler;
import com.inventiq.security.OAuth2AuthenticationSuccessHandler;
import com.inventiq.service.OAuthLoginCodeService;
import com.inventiq.util.HashUtils;
import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.security.oauth2.client.registration.google.client-id=disabled",
        "spring.security.oauth2.client.registration.google.client-secret=disabled"
})
class AuthControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private TokenRevocationRepository tokenRevocationRepository;

    @Autowired
    private OAuthLoginCodeRepository oauthLoginCodeRepository;

    @Autowired
    private OAuthLoginCodeService oauthLoginCodeService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OAuth2AuthenticationSuccessHandler oauth2AuthenticationSuccessHandler;

    @Autowired
    private OAuth2AuthenticationFailureHandler oauth2AuthenticationFailureHandler;

    @Test
    void fullAuthFlowSignupLoginMePasswordResetAndLogout() throws Exception {
        String email = "authflow-" + System.nanoTime() + "@inventiq.test";
        SignupRequest signup = new SignupRequest("Alice Tester", email, "Secret123!");

        MvcResult signupRes = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(signup)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email))
                .andReturn();

        String token = objectMapper.readTree(signupRes.getResponse().getContentAsString()).get("token").asText();

        // Access /api/auth/me with JWT
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Tester"));

        // Duplicate email returns 409
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(signup)))
                .andExpect(status().isConflict());

        // Forgot password & reset
        MvcResult forgotRes = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ForgotPasswordRequest(email))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode forgotJson = objectMapper.readTree(forgotRes.getResponse().getContentAsString());
        String resetToken = forgotJson.get("devResetToken").asText();

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ResetPasswordRequest(resetToken, "NewSecret456!"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        // Login with new password succeeds
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "NewSecret456!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        String newToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();

        // Logout revokes token
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());

        String tokenId = jwtTokenProvider.parseClaims(newToken).getId();
        assertTrue(tokenRevocationRepository.existsById(tokenId));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + newToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void oauthLoginCodesAreHashedSingleUseAndExpiredCodesAreRejected() throws Exception {
        String email = "oauth-code-" + System.nanoTime() + "@inventiq.test";
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SignupRequest("OAuth Code User", email, "Secret123!"))))
                .andExpect(status().isCreated());

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        String code = oauthLoginCodeService.issueCode(user);
        String codeHash = HashUtils.sha256(code);
        assertTrue(oauthLoginCodeRepository.existsById(codeHash));
        assertFalse(oauthLoginCodeRepository.existsById(code));

        MvcResult exchangeResult = mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuthCodeExchangeRequest(code))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email))
                .andReturn();
        String exchangedToken = objectMapper.readTree(exchangeResult.getResponse().getContentAsString())
                .get("token").asText();
        assertFalse(oauthLoginCodeRepository.existsById(codeHash));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + exchangedToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuthCodeExchangeRequest(code))))
                .andExpect(status().isUnauthorized());

        String expiredCode = UUID.randomUUID().toString() + UUID.randomUUID();
        oauthLoginCodeRepository.save(new OAuthLoginCode(
                HashUtils.sha256(expiredCode),
                user,
                Instant.now().minusSeconds(1)));
        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuthCodeExchangeRequest(expiredCode))))
                .andExpect(status().isUnauthorized());

        String unknownCode = UUID.randomUUID().toString() + UUID.randomUUID();
        mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuthCodeExchangeRequest(unknownCode))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void oauthRedirectCarriesOnlyAnExchangeCodeInTheUrlFragment() throws Exception {
        String email = "oauth-redirect-" + System.nanoTime() + "@inventiq.test";
        MockHttpServletResponse response = new MockHttpServletResponse();
        oauth2AuthenticationSuccessHandler.onAuthenticationSuccess(
                new MockHttpServletRequest(), response, googleAuthentication(email, "OAuth Redirect User", true));

        URI redirectUri = URI.create(response.getRedirectedUrl());
        assertNull(redirectUri.getRawQuery());
        assertTrue(redirectUri.getFragment().startsWith("code="));
        assertFalse(response.getRedirectedUrl().contains("token="));
        User createdUser = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertEquals("GOOGLE", createdUser.getAuthProvider());
        assertNull(createdUser.getPasswordHash());

        String code = redirectUri.getFragment().substring("code=".length());
        MvcResult exchange = mockMvc.perform(post("/api/auth/oauth2/exchange")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OAuthCodeExchangeRequest(code))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email))
                .andReturn();
        String jwt = objectMapper.readTree(exchange.getResponse().getContentAsString()).get("token").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void existingGoogleUserCanSignInWithoutChangingExistingFields() throws Exception {
        String email = "google-existing-" + System.nanoTime() + "@inventiq.test";
        User existing = new User();
        existing.setEmail(email);
        existing.setName("Existing Google User");
        existing.setRole("MEMBER");
        existing.setAuthProvider("GOOGLE");
        existing.setAvatar("https://example.test/avatar.png");
        existing.setPasswordResetRequired(false);
        existing = userRepository.saveAndFlush(existing);
        String existingId = existing.getId();

        MockHttpServletResponse response = new MockHttpServletResponse();
        oauth2AuthenticationSuccessHandler.onAuthenticationSuccess(
                new MockHttpServletRequest(), response,
                googleAuthentication(email, "Changed Display Name", true));

        User afterSignIn = userRepository.findById(existingId).orElseThrow();
        assertEquals("Existing Google User", afterSignIn.getName());
        assertEquals("https://example.test/avatar.png", afterSignIn.getAvatar());
        assertNull(afterSignIn.getPasswordHash());
        assertTrue(response.getRedirectedUrl().contains("#code="));
    }

    @Test
    void oauthCallbackRejectsUnverifiedEmailWithoutIssuingCode() throws Exception {
        String email = "oauth-unverified-" + System.nanoTime() + "@inventiq.test";
        MockHttpServletResponse response = new MockHttpServletResponse();
        long storedCodeCount = oauthLoginCodeRepository.count();

        oauth2AuthenticationSuccessHandler.onAuthenticationSuccess(
                new MockHttpServletRequest(), response,
                googleAuthentication(email, "Unverified OAuth User", false));

        assertTrue(response.getRedirectedUrl().contains("error=oauth_email_unverified"));
        assertTrue(userRepository.findByEmailIgnoreCase(email).isEmpty());
        assertEquals(storedCodeCount, oauthLoginCodeRepository.count());
    }

    @Test
    void verifiedGoogleLoginReusesLocalAccountAndPreservesPasswordLogin() throws Exception {
        String email = "google-linked-" + System.nanoTime() + "@inventiq.test";
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SignupRequest("Local User", email, "Secret123!"))))
                .andExpect(status().isCreated());
        User before = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        before.setRole("ADMIN");
        before.setAvatar("https://example.test/local-avatar.png");
        before = userRepository.saveAndFlush(before);
        String userId = before.getId();
        String passwordHash = before.getPasswordHash();
        long storedCodeCount = oauthLoginCodeRepository.count();

        MockHttpServletResponse response = new MockHttpServletResponse();
        oauth2AuthenticationSuccessHandler.onAuthenticationSuccess(
                new MockHttpServletRequest(), response,
                googleAuthentication("  " + email.toUpperCase(java.util.Locale.ROOT) + "  ", "Google User", true));

        assertTrue(response.getRedirectedUrl().contains("#code="));
        assertEquals(storedCodeCount + 1, oauthLoginCodeRepository.count());
        User after = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertEquals("LOCAL", after.getAuthProvider());
        assertEquals(userId, after.getId());
        assertEquals(passwordHash, after.getPasswordHash());
        assertEquals("Local User", after.getName());
        assertEquals("ADMIN", after.getRole());
        assertEquals("https://example.test/local-avatar.png", after.getAvatar());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, "Secret123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.id").value(userId))
                .andExpect(jsonPath("$.user.role").value("ADMIN"));
    }

    @Test
    void differentGoogleEmailCreatesSeparateAccountInsteadOfLinkingByName() throws Exception {
        String localEmail = "local-distinct-" + System.nanoTime() + "@inventiq.test";
        String googleEmail = "google-distinct-" + System.nanoTime() + "@inventiq.test";
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SignupRequest("Same Display Name", localEmail, "Secret123!"))))
                .andExpect(status().isCreated());
        User localUser = userRepository.findByEmailIgnoreCase(localEmail).orElseThrow();

        MockHttpServletResponse response = new MockHttpServletResponse();
        oauth2AuthenticationSuccessHandler.onAuthenticationSuccess(
                new MockHttpServletRequest(), response,
                googleAuthentication(googleEmail, "Same Display Name", true));

        User googleUser = userRepository.findByEmailIgnoreCase(googleEmail).orElseThrow();
        assertTrue(response.getRedirectedUrl().contains("#code="));
        assertFalse(localUser.getId().equals(googleUser.getId()));
        assertEquals(localEmail, localUser.getEmail());
        assertEquals(googleEmail, googleUser.getEmail());
        assertEquals("LOCAL", localUser.getAuthProvider());
        assertEquals("GOOGLE", googleUser.getAuthProvider());
    }

    @Test
    void oauthFailureHandlerReturnsSafeFrontendErrorsForCancellationAndFailure() throws Exception {
        MockHttpServletResponse cancelled = new MockHttpServletResponse();
        oauth2AuthenticationFailureHandler.onAuthenticationFailure(
                new MockHttpServletRequest(),
                cancelled,
                new OAuth2AuthenticationException(new OAuth2Error("access_denied")));
        assertEquals(
                "http://localhost:5173/auth/oauth-callback?error=oauth_cancelled",
                cancelled.getRedirectedUrl());

        MockHttpServletResponse failed = new MockHttpServletResponse();
        oauth2AuthenticationFailureHandler.onAuthenticationFailure(
                new MockHttpServletRequest(),
                failed,
                new OAuth2AuthenticationException(new OAuth2Error("invalid_state_parameter")));
        assertEquals(
                "http://localhost:5173/auth/oauth-callback?error=oauth_failed",
                failed.getRedirectedUrl());
    }

    @Test
    void oauthStatusIsDisabledWhenClientCredentialsAreMissing() throws Exception {
        mockMvc.perform(get("/api/auth/oauth2/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googleEnabled").value(false));
    }

    @Test
    void invalidLoginAndInvalidJwtAreRejected() throws Exception {
        String email = "invalid-login-" + System.nanoTime() + "@inventiq.test";
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new SignupRequest("Invalid Login User", email, "Secret123!"))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginRequest(email, "WrongPassword123!"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer not-a-valid-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void operationalAndApiDocumentationEndpointsAreNotPublic() throws Exception {
        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
    }

    private static UsernamePasswordAuthenticationToken googleAuthentication(
            String email, String name, boolean emailVerified) {
        Instant now = Instant.now();
        DefaultOidcUser oauthUser = new DefaultOidcUser(
                java.util.List.of(new SimpleGrantedAuthority("ROLE_USER")),
                new OidcIdToken(
                        "test-id-token",
                        now.minusSeconds(1),
                        now.plusSeconds(60),
                        java.util.Map.of(
                                "iss", "https://accounts.google.com",
                                "sub", "google-test-subject",
                                "aud", java.util.List.of("inventiq-test-client"),
                                "iat", now.minusSeconds(1),
                                "exp", now.plusSeconds(60),
                                "email", email,
                                "email_verified", emailVerified,
                                "name", name)),
                "sub");
        return new UsernamePasswordAuthenticationToken(oauthUser, null, oauthUser.getAuthorities());
    }
}
