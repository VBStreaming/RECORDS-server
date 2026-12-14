package com.vbstreaming.records.domain.assignment.service;

import com.vbstreaming.records.domain.assignment.dto.AssignmentDtos;
import com.vbstreaming.records.domain.assignment.entity.Assignment;
import com.vbstreaming.records.domain.assignment.entity.AssignmentBatchRequest;
import com.vbstreaming.records.domain.assignment.entity.AssignmentShare;
import com.vbstreaming.records.domain.assignment.repository.AssignmentBatchRequestRepository;
import com.vbstreaming.records.domain.assignment.repository.AssignmentRepository;
import com.vbstreaming.records.domain.assignment.repository.AssignmentShareRepository;
import com.vbstreaming.records.domain.notification.service.NotificationService;
import com.vbstreaming.records.global.exception.Errors;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.OffsetDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.Map;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssignmentService {
    public static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final SecureRandom SHARE_RANDOM = new SecureRandom();
    private static final long SHARE_VALID_DAYS = 30;
    private final AssignmentRepository assignments;
    private final AssignmentBatchRequestRepository batchRequests;
    private final AssignmentShareRepository shares;
    private final NotificationService notifications;
    private final Clock clock;

    @Transactional
    public AssignmentDtos.Response create(UUID userId, AssignmentDtos.CreateRequest request) {
        String title = validTitle(request.title());
        Instant now = Instant.now(clock);
        validateStartDate(request.startDate(), request.dueAt().toLocalDate());
        Assignment assignment = new Assignment(userId, title, request.subject(), request.startDate(), request.dueAt().toInstant(),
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
    public AssignmentDtos.ShareResponse createShare(UUID userId, UUID assignmentId) {
        Assignment assignment = owned(userId, assignmentId);
        Instant now = Instant.now(clock);
        shares.findByAssignmentIdAndRevokedAtIsNull(assignment.getId()).ifPresent(share -> share.setRevokedAt(now));
        shares.flush();
        String token = newShareToken();
        Instant expiresAt = now.plus(SHARE_VALID_DAYS, ChronoUnit.DAYS);
        shares.save(new AssignmentShare(assignment.getId(), hashShareToken(token), expiresAt, now));
        return new AssignmentDtos.ShareResponse(token, expiresAt);
    }

    @Transactional(readOnly = true)
    public AssignmentDtos.SharedResponse getShared(String token) {
        AssignmentShare share = activeShare(token);
        Assignment assignment = assignments.findById(share.getAssignmentId()).orElseThrow(Errors::assignmentShareNotFound);
        return new AssignmentDtos.SharedResponse(assignment.getTitle(), assignment.getSubject(), assignment.getDueAt(),
                assignment.isNotificationsEnabled(), assignment.getStartDate(), assignment.getDueTime(), share.getExpiresAt());
    }

    @Transactional
    public AssignmentDtos.Response addShared(UUID userId, String token) {
        AssignmentShare share = activeShare(token);
        Assignment source = assignments.findById(share.getAssignmentId()).orElseThrow(Errors::assignmentShareNotFound);
        Instant now = Instant.now(clock);
        Assignment copy = new Assignment(userId, source.getTitle(), source.getSubject(), source.getStartDate(), source.getDueAt(),
                source.getDueTime(), source.isNotificationsEnabled(), now);
        Assignment saved = assignments.save(copy);
        notifications.rebuildForAssignment(saved);
        return response(saved, now);
    }

    @Transactional
    public AssignmentDtos.Response update(UUID userId, UUID id, AssignmentDtos.UpdateRequest request) {
        Assignment assignment = owned(userId, id);
        boolean changed = false;
        if (request.title() != null) {
            String title = validTitle(request.title());
            if (!assignment.getTitle().equals(title)) { assignment.setTitle(title); changed = true; }
        }
        if (request.subject() != null && !request.subject().equals(assignment.getSubject())) { assignment.setSubject(request.subject()); changed = true; }
        if (request.dueAt() != null && !assignment.getDueAt().equals(request.dueAt().toInstant())) {
            validateStartDate(assignment.getStartDate(), request.dueAt().toLocalDate());
            assignment.setDueAt(request.dueAt().toInstant());
            assignment.setDueTime(request.dueAt().toLocalTime().withNano(0));
            changed = true;
        }
        if (request.startDateProvided() && !java.util.Objects.equals(request.startDate(), assignment.getStartDate())) {
            validateStartDate(request.startDate(), request.dueAt() == null ? assignment.getDueAt().atZone(KOREA_ZONE).toLocalDate() : request.dueAt().toLocalDate());
            assignment.setStartDate(request.startDate());
            changed = true;
        }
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

    @Transactional
    public List<AssignmentDtos.Response> createBatch(UUID userId, AssignmentDtos.BatchCreateRequest request, String idempotencyKey) {
        String key = idempotencyKey == null ? "" : idempotencyKey.trim();
        if (key.isEmpty() || key.length() > 128) throw Errors.validation();
        AssignmentBatchRequest previous = batchRequests.findByUserIdAndIdempotencyKey(userId, key).orElse(null);
        if (previous != null) return replay(userId, previous);

        // Match PostgreSQL timestamp precision so a replay returns the same creation and update times.
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        List<Assignment> toCreate = new ArrayList<>();
        java.util.Set<String> clientIds = new java.util.HashSet<>();
        for (AssignmentDtos.BatchItem item : request.assignments()) {
            if (!clientIds.add(item.clientAssignmentId())) throw Errors.validation();
            validateStartDate(item.startDate(), item.dueDate());
            LocalTime requestedDueTime = item.parsedDueTime();
            LocalTime dueTime = requestedDueTime == null ? LocalTime.of(23, 59) : requestedDueTime;
            Instant dueAt = item.dueDate().atTime(dueTime).atZone(KOREA_ZONE).toInstant();
            toCreate.add(new Assignment(userId, validTitle(item.title()), item.subject().trim(), item.startDate(), dueAt,
                    requestedDueTime, item.reminderEnabled(), now));
        }
        List<Assignment> saved = assignments.saveAll(toCreate);
        saved.forEach(notifications::rebuildForAssignment);
        String assignmentIds = saved.stream().map(assignment -> assignment.getId().toString()).collect(Collectors.joining(","));
        batchRequests.save(new AssignmentBatchRequest(userId, key, request.extractionBatchId(), assignmentIds, now));
        return saved.stream().map(assignment -> response(assignment, now)).toList();
    }

    @Transactional(readOnly = true)
    public AssignmentDtos.DashboardResponse dashboard(UUID userId) {
        Instant now = Instant.now(clock);
        Assignment nearest = assignments.findFirstByUserIdAndCompletedAtIsNullAndDueAtBeforeOrderByDueAtDescIdAsc(userId, now)
                .orElseGet(() -> assignments.findFirstByUserIdAndCompletedAtIsNullAndDueAtGreaterThanEqualOrderByDueAtAscIdAsc(userId, now).orElse(null));
        return new AssignmentDtos.DashboardResponse(assignments.countByUserIdAndCompletedAtIsNull(userId), nearest == null ? null : response(nearest, now));
    }

    private Assignment owned(UUID userId, UUID id) { return assignments.findByIdAndUserId(id, userId).orElseThrow(Errors::assignmentNotFound); }

    private AssignmentShare activeShare(String token) {
        if (token == null || token.isBlank()) throw Errors.assignmentShareNotFound();
        AssignmentShare share = shares.findByTokenHash(hashShareToken(token)).orElseThrow(Errors::assignmentShareNotFound);
        if (share.getRevokedAt() != null || !share.getExpiresAt().isAfter(Instant.now(clock))) throw Errors.assignmentShareNotFound();
        return share;
    }

    private static String newShareToken() {
        byte[] value = new byte[32];
        SHARE_RANDOM.nextBytes(value);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    private static String hashShareToken(String token) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private static String validTitle(String value) {
        String title = value == null ? "" : value.trim();
        if (title.isEmpty() || title.length() > 100) throw Errors.validation();
        return title;
    }

    private static void validateStartDate(LocalDate startDate, LocalDate dueDate) {
        if (startDate != null && (dueDate == null || startDate.isAfter(dueDate))) throw Errors.validation();
    }

    private List<AssignmentDtos.Response> replay(UUID userId, AssignmentBatchRequest batch) {
        List<UUID> ids;
        try {
            ids = List.of(batch.getAssignmentIds().split(",")).stream().map(UUID::fromString).toList();
        } catch (RuntimeException ex) {
            throw Errors.validation();
        }
        Map<UUID, Assignment> byId = assignments.findAllById(ids).stream()
                .filter(assignment -> assignment.getUserId().equals(userId))
                .collect(Collectors.toMap(Assignment::getId, Function.identity()));
        if (byId.size() != ids.size()) throw Errors.assignmentNotFound();
        Instant now = Instant.now(clock);
        return ids.stream().map(id -> response(byId.get(id), now)).toList();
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
                a.getCompletedAt() != null, a.getCompletedAt(), offset, label, a.getCreatedAt(), a.getUpdatedAt(), a.getStartDate(), a.getDueTime());
    }
}
