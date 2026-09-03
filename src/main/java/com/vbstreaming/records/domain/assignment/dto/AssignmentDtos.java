package com.vbstreaming.records.domain.assignment.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class AssignmentDtos {
    private AssignmentDtos() { }

    public record CreateRequest(@NotBlank @Size(max = 100) String title, @NotBlank @Size(max = 20) String subject,
                                @NotNull OffsetDateTime dueAt, Boolean notificationsEnabled, LocalDate startDate) {
        public CreateRequest {
            if (notificationsEnabled == null) notificationsEnabled = true;
        }
    }

    public static final class UpdateRequest {
        private String title;
        private String subject;
        private OffsetDateTime dueAt;
        private LocalDate startDate;
        private Boolean notificationsEnabled;
        private boolean titleProvided;
        private boolean subjectProvided;
        private boolean dueAtProvided;
        private boolean startDateProvided;
        private boolean notificationsEnabledProvided;

        public UpdateRequest() { }

        @JsonSetter("title")
        public void setTitle(String title) {
            this.title = title;
            titleProvided = true;
        }

        @JsonSetter("subject")
        public void setSubject(String subject) {
            this.subject = subject;
            subjectProvided = true;
        }

        @JsonSetter("dueAt")
        public void setDueAt(OffsetDateTime dueAt) {
            this.dueAt = dueAt;
            dueAtProvided = true;
        }

        @JsonSetter("startDate")
        public void setStartDate(LocalDate startDate) {
            this.startDate = startDate;
            startDateProvided = true;
        }

        @JsonSetter("notificationsEnabled")
        public void setNotificationsEnabled(Boolean notificationsEnabled) {
            this.notificationsEnabled = notificationsEnabled;
            notificationsEnabledProvided = true;
        }

        public String title() { return title; }
        public String subject() { return subject; }
        public OffsetDateTime dueAt() { return dueAt; }
        public LocalDate startDate() { return startDate; }
        public boolean startDateProvided() { return startDateProvided; }
        public Boolean notificationsEnabled() { return notificationsEnabled; }

        @AssertTrue(message = "at least one field is required")
        public boolean hasField() {
            return (titleProvided || subjectProvided || dueAtProvided || startDateProvided || notificationsEnabledProvided)
                    && (!titleProvided || title != null)
                    && (!subjectProvided || subject != null)
                    && (!dueAtProvided || dueAt != null)
                    && (!notificationsEnabledProvided || notificationsEnabled != null);
        }
    }

    public record CompletionRequest(@NotNull Boolean completed) { }

    public record Response(UUID id, String title, String subject, Instant dueAt, boolean notificationsEnabled, boolean completed,
                           Instant completedAt, int dayOffset, String deadlineLabel, Instant createdAt, Instant updatedAt,
                           LocalDate startDate, LocalTime dueTime) { }

    public record ShareResponse(String token, Instant expiresAt) { }

    public record SharedResponse(String title, String subject, Instant dueAt, boolean notificationsEnabled,
                                 LocalDate startDate, LocalTime dueTime, Instant expiresAt) { }

    public record BatchCreateRequest(@NotBlank @Size(max = 100) String extractionBatchId,
                                     @NotEmpty @Size(max = 100) List<@Valid BatchItem> assignments) { }

    public record BatchItem(@NotBlank @Size(max = 100) String clientAssignmentId,
                            @Size(max = 100) String sourceImageId,
                            @NotBlank @Size(max = 100) String title,
                            @NotBlank @Size(max = 20) String subject,
                            LocalDate startDate,
                            @NotNull LocalDate dueDate,
                            @Pattern(regexp = "^$|^([01]\\d|2[0-3]):[0-5]\\d$", message = "HH:mm 형식이어야 합니다.") String dueTime,
                            Boolean reminderEnabled) {
        public BatchItem {
            if (reminderEnabled == null) reminderEnabled = true;
        }
        public LocalTime parsedDueTime() { return dueTime == null || dueTime.isBlank() ? null : LocalTime.parse(dueTime); }
    }

    public record DashboardResponse(long activeCount, Response nearestAssignment) { }

}
