package com.inventiq.repository;

import com.inventiq.entity.TokenRevocation;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenRevocationRepository extends JpaRepository<TokenRevocation, String> {
    long deleteAllByExpiresAtBefore(Instant expiry);
}
