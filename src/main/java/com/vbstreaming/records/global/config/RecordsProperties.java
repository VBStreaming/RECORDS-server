package com.vbstreaming.records.global.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "records")
public record RecordsProperties(
        List<String> corsAllowedOrigins,
        boolean aiExtractionEnabled,
        String openaiApiKey,
        String openaiModel,
        String openaiImageDetail,
        int openaiMaxOutputTokens,
        int openaiMaxRequests,
        double openaiInputUsdPerMillion,
        double openaiCachedInputUsdPerMillion,
        double openaiOutputUsdPerMillion,
        double usdKrwRate,
        String monitoringToken,
        NotificationsProperties notifications) {
    public RecordsProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of("http://localhost:5173") : List.copyOf(corsAllowedOrigins);
        openaiModel = openaiModel == null ? "gpt-5-nano" : openaiModel;
        openaiImageDetail = openaiImageDetail == null ? "high" : openaiImageDetail;
        openaiMaxOutputTokens = openaiMaxOutputTokens == 0 ? 400 : openaiMaxOutputTokens;
        openaiMaxRequests = openaiMaxRequests == 0 ? 14 : openaiMaxRequests;
        openaiInputUsdPerMillion = openaiInputUsdPerMillion <= 0 ? 0.05 : openaiInputUsdPerMillion;
        openaiCachedInputUsdPerMillion = openaiCachedInputUsdPerMillion <= 0 ? 0.005 : openaiCachedInputUsdPerMillion;
        openaiOutputUsdPerMillion = openaiOutputUsdPerMillion <= 0 ? 0.40 : openaiOutputUsdPerMillion;
        usdKrwRate = usdKrwRate <= 0 ? 1400 : usdKrwRate;
        monitoringToken = monitoringToken == null ? "" : monitoringToken;
        notifications = notifications == null ? new NotificationsProperties(null, null, false, "", "", "mailto:admin@example.com") : notifications;
    }

    public record NotificationsProperties(Boolean enabled, Long pollIntervalMs, boolean webPushEnabled,
                                           String vapidPublicKey, String vapidPrivateKey, String vapidSubject) {
        public NotificationsProperties {
            enabled = enabled == null ? true : enabled;
            pollIntervalMs = pollIntervalMs == null ? 30000L : pollIntervalMs;
            vapidSubject = vapidSubject == null || vapidSubject.isBlank() ? "mailto:admin@example.com" : vapidSubject;
        }
    }
}
