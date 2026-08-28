package com.vbstreaming.records.global.config;

import java.security.GeneralSecurityException;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "records.notifications.web-push-enabled", havingValue = "true")
public class WebPushConfig {
    @Bean
    nl.martijndwars.webpush.PushService pushService(RecordsProperties properties) throws GeneralSecurityException {
        java.security.Security.addProvider(new BouncyCastleProvider());
        var notifications = properties.notifications();
        if (notifications.vapidPublicKey() == null || notifications.vapidPublicKey().isBlank()
                || notifications.vapidPrivateKey() == null || notifications.vapidPrivateKey().isBlank()) {
            throw new IllegalStateException("VAPID public/private key가 필요합니다.");
        }
        return new nl.martijndwars.webpush.PushService(notifications.vapidPublicKey(), notifications.vapidPrivateKey(), notifications.vapidSubject());
    }
}
