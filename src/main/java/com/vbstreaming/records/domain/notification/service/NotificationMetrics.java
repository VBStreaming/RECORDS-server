package com.vbstreaming.records.domain.notification.service;

import com.vbstreaming.records.domain.notification.repository.NotificationRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
class NotificationMetrics {
    private final MeterRegistry registry;
    private final Counter due;
    private final Counter delivered;
    private final Counter deferred;
    private final Timer deliveryCycle;

    NotificationMetrics(MeterRegistry registry, NotificationRepository notifications) {
        this.registry = registry;
        this.due = Counter.builder("records.notifications.due").description("Notifications selected for delivery").register(registry);
        this.delivered = Counter.builder("records.notifications.delivered").description("Notifications marked delivered").register(registry);
        this.deferred = Counter.builder("records.notifications.deferred").description("Notifications left for retry").register(registry);
        this.deliveryCycle = Timer.builder("records.notifications.delivery.duration")
                .description("Notification scheduler delivery cycle latency").register(registry);
        Gauge.builder("records.notifications.pending", notifications, NotificationRepository::countByDeliveredAtIsNull)
                .description("Pending notification rows").register(registry);
    }

    void recordDeliveryCycle(int dueCount, int deliveredCount, long startedAtNanos) {
        due.increment(dueCount);
        delivered.increment(deliveredCount);
        deferred.increment(dueCount - deliveredCount);
        deliveryCycle.record(System.nanoTime() - startedAtNanos, TimeUnit.NANOSECONDS);
    }

    void recordPush(String outcome) {
        registry.counter("records.notifications.web.push", "outcome", outcome).increment();
    }
}
