package com.inventiq.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "oauth_login_codes")
public class OAuthLoginCode {

    @Id
    @Column(name = "code_hash", length = 64, nullable = false, updatable = false)
    private String codeHash;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected OAuthLoginCode() {}

    public OAuthLoginCode(String codeHash, User user, Instant expiresAt) {
        this.codeHash = codeHash;
        this.user = user;
        this.expiresAt = expiresAt;
    }

    public String getCodeHash() { return codeHash; }
    public User getUser() { return user; }
    public Instant getExpiresAt() { return expiresAt; }
}
