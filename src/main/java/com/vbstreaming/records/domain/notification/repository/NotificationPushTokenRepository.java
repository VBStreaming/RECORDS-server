package com.vbstreaming.records.domain.notification.repository;

import com.vbstreaming.records.domain.notification.entity.NotificationPushToken;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPushTokenRepository extends JpaRepository<NotificationPushToken, UUID> {
    Optional<NotificationPushToken> findByToken(String token);
    List<NotificationPushToken> findByUserId(UUID userId);
}
