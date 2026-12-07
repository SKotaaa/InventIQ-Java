package com.inventiq.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.client.oidc.authentication.OidcIdTokenValidator;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class OidcIdTokenValidationTest {

    private static final String CLIENT_ID = "inventiq-google-test-client";
    private static final String ISSUER = "https://accounts.google.com";

    private final OidcIdTokenValidator validator = new OidcIdTokenValidator(
            ClientRegistration.withRegistrationId("google")
                    .clientId(CLIENT_ID)
                    .clientSecret("test-secret")
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("http://localhost:8080/login/oauth2/code/google")
                    .authorizationUri("https://accounts.google.com/o/oauth2/v2/auth")
                    .tokenUri("https://www.googleapis.com/oauth2/v4/token")
                    .jwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
                    .issuerUri(ISSUER)
                    .userInfoUri("https://www.googleapis.com/oauth2/v3/userinfo")
                    .userNameAttributeName("sub")
                    .scope("openid", "email", "profile")
                    .clientName("Google")
                    .build());

    @Test
    void acceptsValidGoogleIdTokenClaimsForConfiguredAudience() {
        assertFalse(validator.validate(idToken(ISSUER, List.of(CLIENT_ID), Instant.now().plusSeconds(60))).hasErrors());
    }

    @Test
    void rejectsIdTokenWithIncorrectAudience() {
        assertTrue(validator.validate(
                idToken(ISSUER, List.of("another-client"), Instant.now().plusSeconds(60))).hasErrors());
    }

    @Test
    void rejectsExpiredIdToken() {
        assertTrue(validator.validate(
                idToken(ISSUER, List.of(CLIENT_ID), Instant.now().minusSeconds(60))).hasErrors());
    }

    @Test
    void rejectsIdTokenWithIncorrectIssuer() {
        assertTrue(validator.validate(
                idToken("https://accounts.google.com.attacker.invalid", List.of(CLIENT_ID),
                        Instant.now().plusSeconds(60))).hasErrors());
    }

    @Test
    void rejectsIdTokenWithInvalidSignature() throws Exception {
        KeyPair trustedKey = newRsaKeyPair();
        KeyPair attackerKey = newRsaKeyPair();
        RSAKey signingKey = new RSAKey.Builder((RSAPublicKey) attackerKey.getPublic())
                .privateKey((RSAPrivateKey) attackerKey.getPrivate())
                .keyID("test-key")
                .build();
        Instant now = Instant.now();
        SignedJWT invalidlySignedToken = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("test-key").build(),
                new JWTClaimsSet.Builder()
                        .issuer(ISSUER)
                        .subject("google-test-subject")
                        .audience(CLIENT_ID)
                        .issueTime(Date.from(now.minusSeconds(30)))
                        .expirationTime(Date.from(now.plusSeconds(60)))
                        .build());
        invalidlySignedToken.sign(new RSASSASigner(signingKey));

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) trustedKey.getPublic()).build();
        assertThrows(JwtException.class, () -> decoder.decode(invalidlySignedToken.serialize()));
    }

    private static Jwt idToken(String issuer, List<String> audiences, Instant expiresAt) {
        return Jwt.withTokenValue("test-id-token")
                .header("alg", "RS256")
                .issuer(issuer)
                .subject("google-test-subject")
                .audience(audiences)
                .issuedAt(expiresAt.minusSeconds(120))
                .expiresAt(expiresAt)
                .build();
    }

    private static KeyPair newRsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }
}
