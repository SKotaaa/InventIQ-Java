package com.inventiq.security;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    @Test
    void rejectsSigningSecretsShorterThan256Bits() {
        JwtTokenProvider provider = new JwtTokenProvider("short-secret", 60_000);

        assertThrows(IllegalStateException.class, provider::init);
    }
}
