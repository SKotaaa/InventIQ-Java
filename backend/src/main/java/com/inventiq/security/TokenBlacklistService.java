package com.inventiq.security;

import com.inventiq.entity.TokenRevocation;
import com.inventiq.repository.TokenRevocationRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenBlacklistService {

    private final TokenRevocationRepository tokenRevocationRepository;

    public TokenBlacklistService(TokenRevocationRepository tokenRevocationRepository) {
        this.tokenRevocationRepository = tokenRevocationRepository;
    }

    @Transactional
    public void revoke(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank()) {
            return;
        }
        Instant now = Instant.now();
        tokenRevocationRepository.deleteAllByExpiresAtBefore(now);
        tokenRevocationRepository.save(new TokenRevocation(
                jti,
                expiresAt != null ? expiresAt : now.plusSeconds(86400)
        ));
    }

    @Transactional
    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            return false;
        }
        TokenRevocation revokedToken = tokenRevocationRepository.findById(jti).orElse(null);
        if (revokedToken == null) {
            return false;
        }
        if (!revokedToken.getExpiresAt().isAfter(Instant.now())) {
            tokenRevocationRepository.delete(revokedToken);
            return false;
        }
        return true;
    }
}
