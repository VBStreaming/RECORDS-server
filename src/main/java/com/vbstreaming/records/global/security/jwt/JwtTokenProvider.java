package com.vbstreaming.records.global.security.jwt;

import com.vbstreaming.records.domain.user.entity.User;
import com.vbstreaming.records.domain.auth.entity.RefreshToken;
import com.vbstreaming.records.domain.auth.jwt.JwtPayload;
import com.vbstreaming.records.domain.auth.jwt.JwtTokenType;
import com.vbstreaming.records.domain.auth.repository.AuthTokenRepository;
import com.vbstreaming.records.domain.auth.repository.RefreshTokenRepository;
import com.vbstreaming.records.global.security.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider implements AuthTokenRepository {
    private static final String TOKEN_TYPE_CLAIM = "tokenType";

    private final JwtProperties properties;
    private final RefreshTokenRepository refreshTokens;
    private final SecretKey secretKey;

    public JwtTokenProvider(JwtProperties properties, RefreshTokenRepository refreshTokens) {
        this.properties = properties;
        this.refreshTokens = refreshTokens;
        this.secretKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String createAccessToken(User user) {
        return createToken(user, UUID.randomUUID(), JwtTokenType.ACCESS, properties.accessExpiration());
    }

    @Override
    public String createRefreshToken(User user) {
        UUID tokenId = UUID.randomUUID();
        String token = createToken(user, tokenId, JwtTokenType.REFRESH, properties.refreshExpiration());
        refreshTokens.save(new RefreshToken(tokenId, user.getId(),
                Instant.now().plusSeconds(properties.refreshExpiration())));
        return token;
    }

    @Override
    public boolean consumeRefreshToken(JwtPayload payload) {
        return refreshTokens.consume(payload.tokenId(), payload.userId(), Instant.now()) == 1;
    }

    @Override
    public void revokeRefreshTokens(UUID userId) { refreshTokens.deleteByUserId(userId); }

    @Override
    public Optional<JwtPayload> parsePayload(String token) {
        try {
            return Optional.of(toJwtPayload(getClaims(token)));
        } catch (JwtException | IllegalArgumentException | NullPointerException exception) {
            return Optional.empty();
        }
    }

    private String createToken(User user, UUID tokenId, JwtTokenType tokenType, long expirationSeconds) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime expiresAt = now.plusSeconds(expirationSeconds);
        return Jwts.builder()
                .subject(user.getId().toString())
                .id(tokenId.toString())
                .claim(TOKEN_TYPE_CLAIM, tokenType.name())
                .issuedAt(toDate(now))
                .expiration(toDate(expiresAt))
                .signWith(secretKey)
                .compact();
    }

    private JwtPayload toJwtPayload(Claims claims) {
        return new JwtPayload(
                UUID.fromString(claims.getSubject()),
                UUID.fromString(claims.getId()),
                JwtTokenType.valueOf(claims.get(TOKEN_TYPE_CLAIM, String.class)),
                fromDate(claims.getExpiration()));
    }

    private Claims getClaims(String token) {
        return Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload();
    }

    private static Date toDate(LocalDateTime value) { return Date.from(value.toInstant(ZoneOffset.UTC)); }
    private static LocalDateTime fromDate(Date value) { return LocalDateTime.ofInstant(value.toInstant(), ZoneOffset.UTC); }
}
