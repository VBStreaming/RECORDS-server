package com.vbstreaming.records.domain.notification.repository;

import com.vbstreaming.records.domain.notification.entity.NotificationPushSubscription;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPushSubscriptionRepository extends JpaRepository<NotificationPushSubscription, UUID> {
    Optional<NotificationPushSubscription> findByEndpoint(String endpoint);
    List<NotificationPushSubscription> findByUserId(UUID userId);
}
