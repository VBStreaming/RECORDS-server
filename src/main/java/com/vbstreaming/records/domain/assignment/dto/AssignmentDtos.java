package com.vbstreaming.records.domain.assignment.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

public final class AssignmentDtos {
    private AssignmentDtos() { }

    public record CreateRequest(@NotBlank @Size(max = 100) String title, @NotBlank @Size(max = 20) String subject,
                                @NotNull OffsetDateTime dueAt, Boolean notificationsEnabled) {
        public CreateRequest {
            if (notificationsEnabled == null) notificationsEnabled = true;
        }
    }

    public static final class UpdateRequest {
        private String title;
        private String subject;
        private OffsetDateTime dueAt;
        private Boolean notificationsEnabled;
        private boolean titleProvided;
        private boolean subjectProvided;
        private boolean dueAtProvided;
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

        @JsonSetter("notificationsEnabled")
        public void setNotificationsEnabled(Boolean notificationsEnabled) {
            this.notificationsEnabled = notificationsEnabled;
            notificationsEnabledProvided = true;
        }

        public String title() { return title; }
        public String subject() { return subject; }
        public OffsetDateTime dueAt() { return dueAt; }
        public Boolean notificationsEnabled() { return notificationsEnabled; }

        @AssertTrue(message = "at least one field is required")
        public boolean hasField() {
            return (titleProvided || subjectProvided || dueAtProvided || notificationsEnabledProvided)
                    && (!titleProvided || title != null)
                    && (!subjectProvided || subject != null)
                    && (!dueAtProvided || dueAt != null)
                    && (!notificationsEnabledProvided || notificationsEnabled != null);
        }
    }

    public record CompletionRequest(@NotNull Boolean completed) { }

    public record Response(UUID id, String title, String subject, Instant dueAt, boolean notificationsEnabled, boolean completed,
                           Instant completedAt, int dayOffset, String deadlineLabel, Instant createdAt, Instant updatedAt) { }

    public record DashboardResponse(long activeCount, Response nearestAssignment) { }

}
