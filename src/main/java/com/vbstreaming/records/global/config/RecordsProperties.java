package com.vbstreaming.records.global.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "records")
public record RecordsProperties(
        List<String> corsAllowedOrigins,
        String appBaseUrl,
        String mailFrom,
        boolean aiExtractionEnabled,
        String openaiApiKey,
        String openaiAdminApiKey,
        String openaiModel,
        String openaiImageDetail,
        String openaiReasoningEffort,
        int openaiMaxOutputTokens,
        int openaiMaxRequests,
        double openaiInputUsdPerMillion,
        double openaiCachedInputUsdPerMillion,
        double openaiOutputUsdPerMillion,
        double openaiCreditLimitUsd,
        String openaiCreditStartDate,
        String openaiCreditAlertEmail,
        String hermesWebhookUrl,
        String hermesWebhookSecret,
        double usdKrwRate,
        String monitoringToken,
        NotificationsProperties notifications) {
    public RecordsProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of("http://localhost:5173") : List.copyOf(corsAllowedOrigins);
        appBaseUrl = appBaseUrl == null || appBaseUrl.isBlank() ? "http://localhost:5173" : appBaseUrl.replaceAll("/+$", "");
        mailFrom = mailFrom == null ? "" : mailFrom;
        openaiAdminApiKey = openaiAdminApiKey == null ? "" : openaiAdminApiKey;
        openaiModel = openaiModel == null ? "gpt-5-nano" : openaiModel;
        openaiImageDetail = openaiImageDetail == null ? "high" : openaiImageDetail;
        openaiReasoningEffort = openaiReasoningEffort == null || openaiReasoningEffort.isBlank() ? "none" : openaiReasoningEffort.trim();
        openaiMaxOutputTokens = openaiMaxOutputTokens == 0 ? 400 : openaiMaxOutputTokens;
        openaiMaxRequests = Math.max(openaiMaxRequests, 0);
        openaiInputUsdPerMillion = openaiInputUsdPerMillion <= 0 ? 0.05 : openaiInputUsdPerMillion;
        openaiCachedInputUsdPerMillion = openaiCachedInputUsdPerMillion <= 0 ? 0.005 : openaiCachedInputUsdPerMillion;
        openaiOutputUsdPerMillion = openaiOutputUsdPerMillion <= 0 ? 0.40 : openaiOutputUsdPerMillion;
        openaiCreditLimitUsd = Math.max(openaiCreditLimitUsd, 0);
        openaiCreditStartDate = openaiCreditStartDate == null ? "" : openaiCreditStartDate;
        openaiCreditAlertEmail = openaiCreditAlertEmail == null ? "" : openaiCreditAlertEmail;
        hermesWebhookUrl = hermesWebhookUrl == null ? "" : hermesWebhookUrl;
        hermesWebhookSecret = hermesWebhookSecret == null ? "" : hermesWebhookSecret;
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
