package com.vbstreaming.records.domain.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {
    @Id @UuidGenerator private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(name = "assignment_id", nullable = false) private UUID assignmentId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) private NotificationType type;
    @Column(name = "offset_minutes", nullable = false) private int offsetMinutes;
    @Column(nullable = false, length = 100) private String title;
    @Column(nullable = false, length = 255) private String message;
    @Column(name = "due_at", nullable = false) private Instant dueAt;
    @Column(name = "scheduled_at", nullable = false) private Instant scheduledAt;
    @Column(name = "delivered_at") private Instant deliveredAt;
    @Column(name = "read_at") private Instant readAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public Notification(UUID userId, UUID assignmentId, NotificationType type, int offsetMinutes,
                        String title, String message, Instant dueAt, Instant scheduledAt, Instant now) {
        this.userId = userId;
        this.assignmentId = assignmentId;
        this.type = type;
        this.offsetMinutes = offsetMinutes;
        this.title = title;
        this.message = message;
        this.dueAt = dueAt;
        this.scheduledAt = scheduledAt;
        this.createdAt = now;
    }

    public void deliver(Instant now) { deliveredAt = now; }
    public void read(Instant now) { readAt = now; }
}
