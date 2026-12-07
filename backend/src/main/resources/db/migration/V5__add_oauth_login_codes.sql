CREATE TABLE oauth_login_codes (
    code_hash VARCHAR(64) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    CONSTRAINT pk_oauth_login_codes PRIMARY KEY (code_hash),
    CONSTRAINT fk_oauth_login_codes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_oauth_login_codes_expires_at ON oauth_login_codes (expires_at);
CREATE INDEX idx_oauth_login_codes_user_id ON oauth_login_codes (user_id);
