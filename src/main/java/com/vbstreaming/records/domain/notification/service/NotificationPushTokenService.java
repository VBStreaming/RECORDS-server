package com.vbstreaming.records.domain.notification.service;

import com.vbstreaming.records.domain.notification.entity.NotificationPushToken;
import com.vbstreaming.records.domain.notification.repository.NotificationPushTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationPushTokenService {
    private final NotificationPushTokenRepository tokens;
    private final Clock clock;

    @Transactional
    public void register(UUID userId, String token) {
        Instant now = Instant.now(clock);
        tokens.findByToken(token)
                .ifPresentOrElse(existing -> existing.moveTo(userId, now),
                        () -> tokens.save(new NotificationPushToken(userId, token, now)));
    }
}
