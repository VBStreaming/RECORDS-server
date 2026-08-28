package com.vbstreaming.records.domain.notification.dto;

import com.vbstreaming.records.domain.notification.entity.Notification;
import com.vbstreaming.records.domain.notification.entity.NotificationPreference;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class NotificationDtos {
    private NotificationDtos() { }

    public record Response(UUID id, UUID assignmentId, String type, int offsetMinutes, String title,
                           String message, Instant dueAt, Instant scheduledAt, Instant deliveredAt, Instant readAt) {
        public static Response from(Notification notification) {
            return new Response(notification.getId(), notification.getAssignmentId(), notification.getType().name(),
                    notification.getOffsetMinutes(), notification.getTitle(), notification.getMessage(),
                    notification.getDueAt(), notification.getScheduledAt(), notification.getDeliveredAt(), notification.getReadAt());
        }
    }

    public record UnreadCount(long count) { }

    public record RegisterPushSubscriptionRequest(
            @NotBlank @Size(max = 2048) String endpoint,
            @NotBlank @Size(max = 256) String p256dh,
            @NotBlank @Size(max = 256) String auth) { }

    public record PreferencesResponse(int beforeDeadlineMinutes) {
        public static PreferencesResponse from(NotificationPreference preference) {
            return new PreferencesResponse(preference.getBeforeDeadlineMinutes());
        }
    }

    public record UpdatePreferencesRequest(
            @NotNull @Min(10) @Max(60) Integer beforeDeadlineMinutes) {
        @AssertTrue(message = "beforeDeadlineMinutes must be 10, 30, or 60")
        public boolean isSupported() {
            return beforeDeadlineMinutes != null && (beforeDeadlineMinutes == 10 || beforeDeadlineMinutes == 30 || beforeDeadlineMinutes == 60);
        }
    }
}
