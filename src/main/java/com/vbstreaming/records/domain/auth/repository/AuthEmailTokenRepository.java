package com.vbstreaming.records.domain.auth.repository;

import com.vbstreaming.records.domain.auth.entity.AuthEmailToken;
import com.vbstreaming.records.domain.auth.entity.AuthEmailTokenPurpose;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuthEmailTokenRepository extends JpaRepository<AuthEmailToken, UUID> {
    Optional<AuthEmailToken> findByTokenHashAndPurpose(String tokenHash, AuthEmailTokenPurpose purpose);
    Optional<AuthEmailToken> findByUserIdAndPurpose(UUID userId, AuthEmailTokenPurpose purpose);

    @Modifying
    @Query("delete from AuthEmailToken token where token.userId = :userId and token.purpose = :purpose")
    void deleteByUserIdAndPurpose(@Param("userId") UUID userId, @Param("purpose") AuthEmailTokenPurpose purpose);

    @Modifying
    @Query("delete from AuthEmailToken token where token.expiresAt < :now")
    void deleteExpiredBefore(@Param("now") Instant now);

    long countByPurposeAndExpiresAtAfter(AuthEmailTokenPurpose purpose, Instant now);
}
