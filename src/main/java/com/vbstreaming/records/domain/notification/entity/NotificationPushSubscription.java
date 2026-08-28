package com.vbstreaming.records.domain.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "notification_push_subscriptions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPushSubscription {
    @Id @UuidGenerator private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(nullable = false, length = 2048, unique = true) private String endpoint;
    @Column(nullable = false, length = 256) private String p256dh;
    @Column(nullable = false, length = 256) private String auth;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public NotificationPushSubscription(UUID userId, String endpoint, String p256dh, String auth, Instant now) {
        this.userId = userId;
        this.endpoint = endpoint;
        this.p256dh = p256dh;
        this.auth = auth;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(UUID userId, String p256dh, String auth, Instant now) {
        this.userId = userId;
        this.p256dh = p256dh;
        this.auth = auth;
        this.updatedAt = now;
    }
}
