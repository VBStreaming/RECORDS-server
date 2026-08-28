package com.vbstreaming.records.domain.notification.service;

import com.vbstreaming.records.domain.notification.dto.NotificationDtos;
import com.vbstreaming.records.domain.notification.entity.NotificationPushSubscription;
import com.vbstreaming.records.domain.notification.repository.NotificationPushSubscriptionRepository;
import com.vbstreaming.records.global.exception.Errors;
import java.net.URI;
import java.security.GeneralSecurityException;
import java.security.Security;
import java.util.Base64;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationPushSubscriptionService {
    private final NotificationPushSubscriptionRepository subscriptions;
    private final Clock clock;

    @Transactional
    public void register(UUID userId, NotificationDtos.RegisterPushSubscriptionRequest request) {
        validateEndpoint(request.endpoint());
        validatePublicKey(request.p256dh());
        validateKey(request.auth(), 16);
        Instant now = Instant.now(clock);
        subscriptions.findByEndpoint(request.endpoint())
                .ifPresentOrElse(existing -> existing.update(userId, request.p256dh(), request.auth(), now),
                        () -> subscriptions.save(new NotificationPushSubscription(userId, request.endpoint(), request.p256dh(), request.auth(), now)));
    }

    private static void validateEndpoint(String value) {
        URI endpoint;
        try {
            endpoint = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw Errors.validation();
        }
        if (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null || value.length() > 2048) {
            throw Errors.validation();
        }
    }

    private static void validatePublicKey(String value) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(value);
            if (decoded.length != 65) throw Errors.validation();
            Security.addProvider(new BouncyCastleProvider());
            nl.martijndwars.webpush.Utils.loadPublicKey(decoded);
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw Errors.validation();
        }
    }

    private static void validateKey(String value, int expectedBytes) {
        try {
            if (Base64.getUrlDecoder().decode(value).length != expectedBytes) throw Errors.validation();
        } catch (IllegalArgumentException exception) {
            throw Errors.validation();
        }
    }
}
