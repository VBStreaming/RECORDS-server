package com.vbstreaming.records.domain.assignment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "assignments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Assignment {
    @Id @UuidGenerator private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Setter @Column(nullable = false, length = 100) private String title;
    @Setter @Column(nullable = false, length = 20) private String subject;
    @Setter @Column(name = "due_at", nullable = false) private Instant dueAt;
    @Setter @Column(name = "due_time") private LocalTime dueTime;
    @Setter @Column(name = "start_date") private LocalDate startDate;
    @Setter @Column(name = "notifications_enabled", nullable = false) private boolean notificationsEnabled = true;
    @Setter @Column(name = "completed_at") private Instant completedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Setter @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    public Assignment(UUID userId, String title, String subject, Instant dueAt, boolean notificationsEnabled, Instant now) {
        this(userId, title, subject, null, dueAt, localTime(dueAt), notificationsEnabled, now);
    }

    public Assignment(UUID userId, String title, String subject, LocalDate startDate, Instant dueAt,
                      boolean notificationsEnabled, Instant now) {
        this(userId, title, subject, startDate, dueAt, localTime(dueAt), notificationsEnabled, now);
    }

    public Assignment(UUID userId, String title, String subject, LocalDate startDate, Instant dueAt, LocalTime dueTime,
                      boolean notificationsEnabled, Instant now) {
        this.userId = userId; this.title = title; this.subject = subject; this.dueAt = dueAt;
        this.dueTime = dueTime;
        this.startDate = startDate;
        this.notificationsEnabled = notificationsEnabled;
        this.createdAt = now; this.updatedAt = now;
    }

    private static LocalTime localTime(Instant dueAt) {
        return dueAt.atZone(ZoneId.of("Asia/Seoul")).toLocalTime().withNano(0);
    }

    @PrePersist void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = createdAt;
    }

}
