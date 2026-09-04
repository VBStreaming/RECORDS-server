package com.vbstreaming.records.domain.notification.service;

import com.vbstreaming.records.domain.assignment.entity.Assignment;
import com.vbstreaming.records.domain.assignment.repository.AssignmentRepository;
import com.vbstreaming.records.domain.notification.dto.NotificationDtos;
import com.vbstreaming.records.domain.notification.entity.Notification;
import com.vbstreaming.records.domain.notification.entity.NotificationPreference;
import com.vbstreaming.records.domain.notification.entity.NotificationType;
import com.vbstreaming.records.domain.notification.repository.NotificationPreferenceRepository;
import com.vbstreaming.records.domain.notification.repository.NotificationRepository;
import com.vbstreaming.records.global.exception.Errors;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalTime D_MINUS_7_TIME = LocalTime.of(7, 0);
    private static final LocalTime D_MINUS_4_TIME = LocalTime.of(7, 0);
    private static final LocalTime D_MINUS_1_TIME = LocalTime.of(7, 0);
    private static final LocalTime D_DAY_TIME = LocalTime.of(7, 30);
    private static final int DEFAULT_BEFORE_DEADLINE_MINUTES = 60;

    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository preferences;
    private final AssignmentRepository assignments;
    private final Clock clock;
    private final Optional<WebPushService> webPush;
    private final NotificationMetrics metrics;

    @Transactional
    public void rebuildForAssignment(Assignment assignment) {
        notifications.deletePendingByAssignmentId(assignment.getId());
        if (assignment.getCompletedAt() == null) addSchedules(assignment, preferenceFor(assignment.getUserId()), Instant.now(clock));
    }

    @Transactional
    public void cancelPendingForAssignment(UUID assignmentId) {
        notifications.deletePendingByAssignmentId(assignmentId);
    }

    @Transactional(readOnly = true)
    public List<NotificationDtos.Response> list(UUID userId, boolean unreadOnly, int limit) {
        PageRequest page = PageRequest.of(0, Math.min(Math.max(limit, 1), 50));
        List<Notification> values = unreadOnly
                ? notifications.findByUserIdAndDeliveredAtIsNotNullAndReadAtIsNullOrderByCreatedAtDesc(userId)
                : notifications.findByUserIdAndDeliveredAtIsNotNullOrderByCreatedAtDesc(userId, page);
        return values.stream().limit(page.getPageSize()).map(NotificationDtos.Response::from).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notifications.countByUserIdAndDeliveredAtIsNotNullAndReadAtIsNull(userId);
    }

    @Transactional
    public NotificationDtos.Response read(UUID userId, UUID id) {
        Notification notification = notifications.findByIdAndUserIdAndDeliveredAtIsNotNull(id, userId)
                .orElseThrow(Errors::notificationNotFound);
        notification.read(Instant.now(clock));
        return NotificationDtos.Response.from(notification);
    }

    @Transactional
    public void readAll(UUID userId) {
        Instant now = Instant.now(clock);
        notifications.findByUserIdAndDeliveredAtIsNotNullAndReadAtIsNullOrderByCreatedAtDesc(userId)
                .forEach(notification -> notification.read(now));
    }

    @Transactional(readOnly = true)
    public NotificationDtos.PreferencesResponse preferences(UUID userId) {
        return NotificationDtos.PreferencesResponse.from(preferenceFor(userId));
    }

    @Transactional
    public NotificationDtos.PreferencesResponse updatePreferences(UUID userId, int beforeDeadlineMinutes) {
        if (!NotificationPreference.supports(beforeDeadlineMinutes)) throw Errors.validation();
        Instant now = Instant.now(clock);
        NotificationPreference preference = preferences.findById(userId)
                .orElseGet(() -> new NotificationPreference(userId, DEFAULT_BEFORE_DEADLINE_MINUTES, now));
        preference.update(beforeDeadlineMinutes, now);
        preferences.save(preference);
        notifications.deletePendingByUserId(userId);
        assignments.findByUserIdAndCompletedAtIsNullAndDueAtAfter(userId, now)
                .forEach(assignment -> addSchedules(assignment, preference, now));
        return NotificationDtos.PreferencesResponse.from(preference);
    }

    @Transactional
    public int deliverDue() {
        long startedAtNanos = System.nanoTime();
        Instant now = Instant.now(clock);
        List<Notification> due = notifications.findTop100ByDeliveredAtIsNullAndScheduledAtLessThanEqualOrderByScheduledAtAsc(now);
        int delivered = 0;
        for (Notification notification : due) {
            if (webPush.isEmpty() || webPush.get().send(notification)) {
                notification.deliver(now);
                delivered++;
            }
        }
        metrics.recordDeliveryCycle(due.size(), delivered, startedAtNanos);
        return delivered;
    }

    private NotificationPreference preferenceFor(UUID userId) {
        return preferences.findById(userId).orElseGet(() -> new NotificationPreference(userId, DEFAULT_BEFORE_DEADLINE_MINUTES, Instant.now(clock)));
    }

    private void addSchedules(Assignment assignment, NotificationPreference preference, Instant now) {
        Instant dueAt = assignment.getDueAt();
        LocalDate dueDate = dueAt.atZone(KOREA_ZONE).toLocalDate();
        if (!assignment.isNotificationsEnabled()) return;
        List<Notification> schedules = new ArrayList<>();
        addIfRelevant(schedules, assignment, NotificationType.D_MINUS_7, -7,
                at(dueDate.minusDays(7), D_MINUS_7_TIME), now);
        addIfRelevant(schedules, assignment, NotificationType.D_MINUS_4, -4,
                at(dueDate.minusDays(4), D_MINUS_4_TIME), now);
        addIfRelevant(schedules, assignment, NotificationType.D_MINUS_1, -1,
                at(dueDate.minusDays(1), D_MINUS_1_TIME), now);

        Instant dDayAt = at(dueDate, D_DAY_TIME);
        if (!dDayAt.isBefore(dueAt)) dDayAt = dueAt.minusSeconds(600);
        addIfRelevant(schedules, assignment, NotificationType.D_DAY, 0, dDayAt, now);

        int beforeMinutes = preference.getBeforeDeadlineMinutes();
        Instant beforeAt = dueAt.minusSeconds(beforeMinutes * 60L);
        if (beforeAt.isAfter(now) && beforeAt.isBefore(dueAt)) {
            schedules.add(new Notification(assignment.getUserId(), assignment.getId(), NotificationType.BEFORE_DEADLINE,
                    beforeMinutes, "마감 임박 알림", message(assignment, NotificationType.BEFORE_DEADLINE, beforeMinutes),
                    dueAt, beforeAt, now));
        } else {
            Instant lateFallbackAt = dueAt.minusSeconds(600);
            if (lateFallbackAt.isAfter(now) && lateFallbackAt.isBefore(dueAt)) {
                schedules.add(new Notification(assignment.getUserId(), assignment.getId(), NotificationType.BEFORE_DEADLINE,
                        10, "마감 임박 알림", message(assignment, NotificationType.BEFORE_DEADLINE, 10),
                        dueAt, lateFallbackAt, now));
            }
        }
        notifications.saveAll(schedules);
    }

    private void addIfRelevant(List<Notification> schedules, Assignment assignment, NotificationType type, int offsetMinutes,
                               Instant triggerAt, Instant now) {
        if (!triggerAt.isAfter(now) || !triggerAt.isBefore(assignment.getDueAt())) return;
        schedules.add(new Notification(assignment.getUserId(), assignment.getId(), type, offsetMinutes,
                "마감 알림", message(assignment, type, offsetMinutes), assignment.getDueAt(), triggerAt, now));
    }

    private static Instant at(LocalDate date, LocalTime time) {
        return date.atTime(time).atZone(KOREA_ZONE).toInstant();
    }

    private static String message(Assignment assignment, NotificationType type, int offsetMinutes) {
        return switch (type) {
            case D_MINUS_7 -> assignment.getTitle() + " 마감까지 7일 남았습니다.";
            case D_MINUS_4 -> assignment.getTitle() + " 마감까지 4일 남았습니다.";
            case D_MINUS_1 -> assignment.getTitle() + " 마감이 내일입니다.";
            case D_DAY -> assignment.getTitle() + " 마감이 오늘입니다.";
            case BEFORE_DEADLINE -> assignment.getTitle() + " 마감까지 " + beforeLabel(offsetMinutes) + " 남았습니다.";
        };
    }

    private static String beforeLabel(int minutes) {
        return switch (minutes) {
            case 10 -> "10분";
            case 30 -> "30분";
            default -> "1시간";
        };
    }
}
