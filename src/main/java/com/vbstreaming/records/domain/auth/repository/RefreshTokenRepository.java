package com.vbstreaming.records.domain.auth.repository;

import com.vbstreaming.records.domain.auth.entity.RefreshToken;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
    void deleteByUserId(UUID userId);

    @Modifying
    @Query("update RefreshToken token set token.consumedAt = :now "
            + "where token.id = :id and token.userId = :userId "
            + "and token.consumedAt is null and token.expiresAt > :now")
    int consume(@Param("id") UUID id, @Param("userId") UUID userId, @Param("now") Instant now);
}
