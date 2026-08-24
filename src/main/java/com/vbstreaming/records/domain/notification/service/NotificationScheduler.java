package com.vbstreaming.records.domain.notification.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "records.notifications.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationScheduler {
    private final NotificationService service;

    @Scheduled(fixedDelayString = "${records.notifications.poll-interval-ms:30000}")
    public void deliverDueNotifications() { service.deliverDue(); }
}
