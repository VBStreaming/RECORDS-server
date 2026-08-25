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
@Table(name = "notification_push_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPushToken {
    @Id @UuidGenerator private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(nullable = false, length = 4096, unique = true) private String token;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public NotificationPushToken(UUID userId, String token, Instant now) {
        this.userId = userId;
        this.token = token;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void moveTo(UUID userId, Instant now) {
        this.userId = userId;
        this.updatedAt = now;
    }
}
