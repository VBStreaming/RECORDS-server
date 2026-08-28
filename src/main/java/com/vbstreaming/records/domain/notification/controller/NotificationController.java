package com.vbstreaming.records.domain.notification.controller;

import com.vbstreaming.records.domain.auth.repository.CurrentActorProvider;
import com.vbstreaming.records.domain.notification.dto.NotificationDtos;
import com.vbstreaming.records.domain.notification.service.NotificationService;
import com.vbstreaming.records.domain.notification.service.NotificationPushSubscriptionService;
import com.vbstreaming.records.global.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService service;
    private final NotificationPushSubscriptionService pushSubscriptions;
    private final CurrentActorProvider currentActorProvider;

    @GetMapping
    ApiResponse<List<NotificationDtos.Response>> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return ApiResponse.success(service.list(currentActorProvider.getCurrentActor().userId(), unreadOnly, limit));
    }

    @GetMapping("/unread-count")
    ApiResponse<NotificationDtos.UnreadCount> unreadCount() {
        return ApiResponse.success(new NotificationDtos.UnreadCount(service.unreadCount(currentActorProvider.getCurrentActor().userId())));
    }

    @PutMapping("/{id}/read")
    ApiResponse<NotificationDtos.Response> read(@PathVariable UUID id) {
        return ApiResponse.success(service.read(currentActorProvider.getCurrentActor().userId(), id));
    }

    @PutMapping("/read-all")
    ApiResponse<Void> readAll() {
        service.readAll(currentActorProvider.getCurrentActor().userId());
        return ApiResponse.success(null);
    }

    @GetMapping("/preferences")
    ApiResponse<NotificationDtos.PreferencesResponse> preferences() {
        return ApiResponse.success(service.preferences(currentActorProvider.getCurrentActor().userId()));
    }

    @PutMapping("/preferences")
    ApiResponse<NotificationDtos.PreferencesResponse> updatePreferences(@Valid @RequestBody NotificationDtos.UpdatePreferencesRequest request) {
        return ApiResponse.success(service.updatePreferences(currentActorProvider.getCurrentActor().userId(), request.beforeDeadlineMinutes()));
    }

    @PostMapping("/push-subscriptions")
    ApiResponse<Void> registerPushSubscription(@Valid @RequestBody NotificationDtos.RegisterPushSubscriptionRequest request) {
        pushSubscriptions.register(currentActorProvider.getCurrentActor().userId(), request);
        return ApiResponse.success();
    }
}
