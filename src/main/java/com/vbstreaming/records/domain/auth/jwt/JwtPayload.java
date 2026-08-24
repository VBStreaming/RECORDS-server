package com.vbstreaming.records.domain.auth.jwt;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

public record JwtPayload(UUID userId, UUID tokenId, JwtTokenType tokenType, LocalDateTime expiresAt) {
    public JwtPayload {
        Objects.requireNonNull(userId);
        Objects.requireNonNull(tokenId);
        Objects.requireNonNull(tokenType);
        Objects.requireNonNull(expiresAt);
    }

    public boolean isType(JwtTokenType expectedTokenType) { return tokenType == expectedTokenType; }
}
