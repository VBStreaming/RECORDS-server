package com.vbstreaming.records.domain.auth.repository;

import com.vbstreaming.records.domain.user.entity.User;
import com.vbstreaming.records.domain.auth.jwt.JwtPayload;
import java.util.Optional;
import java.util.UUID;

public interface AuthTokenRepository {
    String createAccessToken(User user);
    String createRefreshToken(User user);
    Optional<JwtPayload> parsePayload(String token);
    boolean consumeRefreshToken(JwtPayload payload);
    void revokeRefreshTokens(UUID userId);
}
