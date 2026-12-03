CREATE TABLE auth_refresh_session (
    session_id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(100) NOT NULL,
    token_hash CHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (session_id),
    CONSTRAINT uk_auth_refresh_session_token_hash UNIQUE (token_hash),
    INDEX idx_auth_refresh_session_expires_at (expires_at)
) ENGINE=InnoDB;
