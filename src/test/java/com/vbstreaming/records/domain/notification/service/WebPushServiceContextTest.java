package com.vbstreaming.records.domain.notification.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.vbstreaming.records.domain.notification.repository.NotificationPushSubscriptionRepository;
import nl.martijndwars.webpush.PushService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.ObjectMapper;

class WebPushServiceContextTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withBean(PushService.class, PushService::new)
            .withBean(NotificationPushSubscriptionRepository.class, () -> mock(NotificationPushSubscriptionRepository.class))
            .withBean(NotificationMetrics.class, () -> mock(NotificationMetrics.class))
            .withBean(ObjectMapper.class, ObjectMapper::new)
            .withUserConfiguration(WebPushService.class);

    @Test
    void registersOnlyWhenWebPushIsEnabled() {
        context.withPropertyValues("records.notifications.web-push-enabled=true")
                .run(application -> assertTrue(application.containsBean("webPushService")));
        context.withPropertyValues("records.notifications.web-push-enabled=false")
                .run(application -> assertFalse(application.containsBean("webPushService")));
    }
}
