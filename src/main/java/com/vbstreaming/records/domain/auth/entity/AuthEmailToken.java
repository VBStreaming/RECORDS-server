package com.vbstreaming.records.domain.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "auth_email_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuthEmailToken {
    @Id private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32) private AuthEmailTokenPurpose purpose;
    @Column(name = "token_hash", nullable = false, length = 64, unique = true) private String tokenHash;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "failed_attempts", nullable = false) private int failedAttempts;

    public AuthEmailToken(UUID userId, AuthEmailTokenPurpose purpose, String tokenHash, Instant expiresAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.purpose = purpose;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.createdAt = Instant.now();
        this.failedAttempts = 0;
    }

    public boolean isExpired(Instant now) { return !expiresAt.isAfter(now); }
    public void registerFailedAttempt() { failedAttempts++; }
    public boolean hasTooManyFailedAttempts() { return failedAttempts >= 5; }
}
