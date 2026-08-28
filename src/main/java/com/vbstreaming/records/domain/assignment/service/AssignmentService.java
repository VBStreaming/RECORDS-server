package com.vbstreaming.records.domain.assignment.service;

import com.vbstreaming.records.domain.assignment.dto.AssignmentDtos;
import com.vbstreaming.records.domain.assignment.entity.Assignment;
import com.vbstreaming.records.domain.assignment.repository.AssignmentRepository;
import com.vbstreaming.records.domain.notification.service.NotificationService;
import com.vbstreaming.records.global.exception.Errors;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssignmentService {
    public static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private final AssignmentRepository assignments;
    private final NotificationService notifications;
    private final Clock clock;

    @Transactional
    public AssignmentDtos.Response create(UUID userId, AssignmentDtos.CreateRequest request) {
        String title = validTitle(request.title());
        Instant now = Instant.now(clock);
        Assignment assignment = new Assignment(userId, title, request.subject(), request.dueAt().toInstant(),
                request.notificationsEnabled(), now);
        Assignment saved = assignments.save(assignment);
        notifications.rebuildForAssignment(saved);
        return response(saved, now);
    }

    @Transactional(readOnly = true)
    public List<AssignmentDtos.Response> list(UUID userId, LocalDate from, LocalDate to, Boolean completed) {
        Instant start = from.atStartOfDay(KOREA_ZONE).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(KOREA_ZONE).toInstant();
        List<Assignment> values = assignments.findByUserIdAndDueAtGreaterThanEqualAndDueAtLessThan(userId, start, end).stream()
                .filter(a -> completed == null || (a.getCompletedAt() != null) == completed)
                .sorted(Comparator.comparing((Assignment a) -> a.getCompletedAt() == null ? 0 : 1)
                        .thenComparing(a -> a.getCompletedAt() == null ? a.getDueAt() : Instant.MAX)
                        .thenComparing(a -> a.getCompletedAt() == null ? Instant.MIN : a.getCompletedAt(), Comparator.reverseOrder())
                        .thenComparing(Assignment::getId))
                .toList();
        Instant now = Instant.now(clock);
        return values.stream().map(a -> response(a, now)).toList();
    }

    @Transactional(readOnly = true)
    public AssignmentDtos.Response get(UUID userId, UUID id) { return response(owned(userId, id), Instant.now(clock)); }

    @Transactional
    public AssignmentDtos.Response update(UUID userId, UUID id, AssignmentDtos.UpdateRequest request) {
        Assignment assignment = owned(userId, id);
        boolean changed = false;
        if (request.title() != null) {
            String title = validTitle(request.title());
            if (!assignment.getTitle().equals(title)) { assignment.setTitle(title); changed = true; }
        }
        if (request.subject() != null && !request.subject().equals(assignment.getSubject())) { assignment.setSubject(request.subject()); changed = true; }
        if (request.dueAt() != null && !assignment.getDueAt().equals(request.dueAt().toInstant())) { assignment.setDueAt(request.dueAt().toInstant()); changed = true; }
        if (request.notificationsEnabled() != null && assignment.isNotificationsEnabled() != request.notificationsEnabled()) {
            assignment.setNotificationsEnabled(request.notificationsEnabled());
            changed = true;
        }
        Instant now = Instant.now(clock);
        if (changed) assignment.setUpdatedAt(now);
        if (changed) notifications.rebuildForAssignment(assignment);
        return response(assignment, now);
    }

    @Transactional
    public AssignmentDtos.Response completion(UUID userId, UUID id, boolean completed) {
        Assignment assignment = owned(userId, id);
        boolean current = assignment.getCompletedAt() != null;
        Instant now = Instant.now(clock);
        if (current != completed) { assignment.setCompletedAt(completed ? now : null); assignment.setUpdatedAt(now); }
        if (current != completed) {
            if (completed) notifications.cancelPendingForAssignment(id);
            else notifications.rebuildForAssignment(assignment);
        }
        return response(assignment, now);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Assignment assignment = owned(userId, id);
        notifications.cancelPendingForAssignment(assignment.getId());
        assignments.delete(assignment);
    }

    @Transactional(readOnly = true)
    public AssignmentDtos.DashboardResponse dashboard(UUID userId) {
        Instant now = Instant.now(clock);
        Assignment nearest = assignments.findFirstByUserIdAndCompletedAtIsNullAndDueAtBeforeOrderByDueAtDescIdAsc(userId, now)
                .orElseGet(() -> assignments.findFirstByUserIdAndCompletedAtIsNullAndDueAtGreaterThanEqualOrderByDueAtAscIdAsc(userId, now).orElse(null));
        return new AssignmentDtos.DashboardResponse(assignments.countByUserIdAndCompletedAtIsNull(userId), nearest == null ? null : response(nearest, now));
    }

    private Assignment owned(UUID userId, UUID id) { return assignments.findByIdAndUserId(id, userId).orElseThrow(Errors::assignmentNotFound); }

    private static String validTitle(String value) {
        String title = value == null ? "" : value.trim();
        if (title.isEmpty() || title.length() > 100) throw Errors.validation();
        return title;
    }

    static int dayOffset(Instant dueAt, Instant now) {
        LocalDate due = dueAt.atZone(KOREA_ZONE).toLocalDate();
        LocalDate current = now.atZone(KOREA_ZONE).toLocalDate();
        return (int) ChronoUnit.DAYS.between(current, due);
    }

    static AssignmentDtos.Response response(Assignment a, Instant now) {
        int offset = dayOffset(a.getDueAt(), now);
        String label = offset > 0 ? "D-" + offset : offset == 0 ? "D-Day" : Math.abs(offset) + "일 지남";
        return new AssignmentDtos.Response(a.getId(), a.getTitle(), a.getSubject(), a.getDueAt().atOffset(ZoneOffset.UTC).toInstant(), a.isNotificationsEnabled(),
                a.getCompletedAt() != null, a.getCompletedAt(), offset, label, a.getCreatedAt(), a.getUpdatedAt());
    }
}
