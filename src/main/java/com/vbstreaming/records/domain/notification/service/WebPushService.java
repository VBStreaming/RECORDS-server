package com.vbstreaming.records.domain.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vbstreaming.records.domain.notification.entity.NotificationPushSubscription;
import com.vbstreaming.records.domain.notification.repository.NotificationPushSubscriptionRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.HttpResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@ConditionalOnBean(nl.martijndwars.webpush.PushService.class)
public class WebPushService {
    private final nl.martijndwars.webpush.PushService pushService;
    private final NotificationPushSubscriptionRepository subscriptions;
    private final ObjectMapper objectMapper;

    public WebPushService(nl.martijndwars.webpush.PushService pushService,
                          NotificationPushSubscriptionRepository subscriptions,
                          ObjectMapper objectMapper) {
        this.pushService = pushService;
        this.subscriptions = subscriptions;
        this.objectMapper = objectMapper;
    }

    public boolean send(com.vbstreaming.records.domain.notification.entity.Notification notification) {
        List<NotificationPushSubscription> recipients = subscriptions.findByUserId(notification.getUserId());
        if (recipients.isEmpty()) return true;
        boolean delivered = false;
        for (NotificationPushSubscription recipient : recipients) {
            try {
                HttpResponse response = pushService.send(new nl.martijndwars.webpush.Notification(
                        recipient.getEndpoint(), recipient.getP256dh(), recipient.getAuth(), payload(notification), 3600));
                int status = response.getStatusLine().getStatusCode();
                if (status == 404 || status == 410) subscriptions.delete(recipient);
                else if (status >= 200 && status < 300) delivered = true;
                else log.warn("Web Push delivery failed with status {} for user {}", status, notification.getUserId());
            } catch (Exception exception) {
                log.warn("Web Push delivery failed for user {}", notification.getUserId(), exception);
            }
        }
        return delivered || subscriptions.findByUserId(notification.getUserId()).isEmpty();
    }

    private byte[] payload(com.vbstreaming.records.domain.notification.entity.Notification notification) throws JsonProcessingException {
        return objectMapper.writeValueAsString(new PushPayload(notification.getId(), notification.getAssignmentId(),
                notification.getType().name(), notification.getTitle(), notification.getMessage(), notification.getDueAt()))
                .getBytes(StandardCharsets.UTF_8);
    }

    private record PushPayload(java.util.UUID notificationId, java.util.UUID assignmentId, String type,
                               String title, String message, java.time.Instant dueAt) { }
}
