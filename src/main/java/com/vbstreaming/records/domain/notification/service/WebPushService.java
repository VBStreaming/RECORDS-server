package com.vbstreaming.records.domain.notification.service;

import com.vbstreaming.records.domain.notification.entity.NotificationPushSubscription;
import com.vbstreaming.records.domain.notification.repository.NotificationPushSubscriptionRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
@Slf4j
@ConditionalOnProperty(name = "records.notifications.web-push-enabled", havingValue = "true")
public class WebPushService {
    private final nl.martijndwars.webpush.PushService pushService;
    private final NotificationPushSubscriptionRepository subscriptions;
    private final ObjectMapper objectMapper;
    private final NotificationMetrics metrics;

    public WebPushService(nl.martijndwars.webpush.PushService pushService,
                          NotificationPushSubscriptionRepository subscriptions,
                          ObjectMapper objectMapper,
                          NotificationMetrics metrics) {
        this.pushService = pushService;
        this.subscriptions = subscriptions;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    public boolean send(com.vbstreaming.records.domain.notification.entity.Notification notification) {
        try {
            return send(notification.getUserId(), payload(notification), true);
        } catch (JacksonException exception) {
            metrics.recordPush("exception");
            log.warn("Web Push payload creation failed for user {}", notification.getUserId(), exception);
            return false;
        }
    }

    public boolean send(UUID userId, String notificationId, String title, String message) {
        try {
            byte[] payload = objectMapper.writeValueAsString(new SystemPushPayload(notificationId, title, message))
                    .getBytes(StandardCharsets.UTF_8);
            return send(userId, payload, false);
        } catch (JacksonException exception) {
            metrics.recordPush("exception");
            log.warn("Web Push payload creation failed for user {}", userId, exception);
            return false;
        }
    }

    private boolean send(UUID userId, byte[] payload, boolean emptyRecipientsAreDelivered) {
        List<NotificationPushSubscription> recipients = subscriptions.findByUserId(userId);
        if (recipients.isEmpty()) return emptyRecipientsAreDelivered;
        boolean delivered = true;
        for (NotificationPushSubscription recipient : recipients) {
            try {
                HttpResponse response = pushService.send(new nl.martijndwars.webpush.Notification(
                        recipient.getEndpoint(), recipient.getP256dh(), recipient.getAuth(), payload, 3600),
                        nl.martijndwars.webpush.Encoding.AES128GCM);
                int status = response.getStatusLine().getStatusCode();
                if (status == 404 || status == 410) {
                    subscriptions.delete(recipient);
                    metrics.recordPush("expired");
                }
                else if (status < 200 || status >= 300) {
                    delivered = false;
                    metrics.recordPush("failed");
                    log.warn("Web Push delivery failed with status {} for user {}", status, userId);
                } else {
                    metrics.recordPush("success");
                }
            } catch (Exception exception) {
                delivered = false;
                metrics.recordPush("exception");
                log.warn("Web Push delivery failed for user {}", userId, exception);
            }
        }
        return delivered;
    }

    private byte[] payload(com.vbstreaming.records.domain.notification.entity.Notification notification) throws JacksonException {
        return objectMapper.writeValueAsString(new PushPayload(notification.getId(), notification.getAssignmentId(),
                        notification.getType().name(), notification.getTitle(), notification.getMessage(), notification.getDueAt()))
                .getBytes(StandardCharsets.UTF_8);
    }

    private record PushPayload(java.util.UUID notificationId, java.util.UUID assignmentId, String type,
                               String title, String message, java.time.Instant dueAt) { }

    private record SystemPushPayload(String notificationId, String title, String message) { }
}
