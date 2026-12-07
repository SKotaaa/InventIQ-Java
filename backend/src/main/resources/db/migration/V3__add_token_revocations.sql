CREATE TABLE token_revocations (
    jti VARCHAR(36) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_token_revocations PRIMARY KEY (jti)
);

CREATE INDEX idx_token_revocations_expires_at ON token_revocations (expires_at);
