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

@Entity
@Table(name = "notification_preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPreference {
    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "before_deadline_minutes", nullable = false)
    private int beforeDeadlineMinutes;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public NotificationPreference(UUID userId, int beforeDeadlineMinutes, Instant now) {
        this.userId = userId;
        this.beforeDeadlineMinutes = beforeDeadlineMinutes;
        this.updatedAt = now;
    }

    public void update(int beforeDeadlineMinutes, Instant now) {
        this.beforeDeadlineMinutes = beforeDeadlineMinutes;
        this.updatedAt = now;
    }

    public static boolean supports(int minutes) {
        return minutes == 10 || minutes == 30 || minutes == 60;
    }
}
