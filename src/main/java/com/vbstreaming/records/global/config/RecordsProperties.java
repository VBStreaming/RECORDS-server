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
        String firebaseCredentialsPath,
        boolean fcmEnabled) {
    public RecordsProperties {
        corsAllowedOrigins = corsAllowedOrigins == null ? List.of("http://localhost:5173") : List.copyOf(corsAllowedOrigins);
        openaiModel = openaiModel == null ? "gpt-5-nano" : openaiModel;
        openaiImageDetail = openaiImageDetail == null ? "high" : openaiImageDetail;
        openaiMaxOutputTokens = openaiMaxOutputTokens == 0 ? 400 : openaiMaxOutputTokens;
        openaiMaxRequests = openaiMaxRequests == 0 ? 14 : openaiMaxRequests;
        firebaseCredentialsPath = firebaseCredentialsPath == null || firebaseCredentialsPath.isBlank()
                ? "service-accounts.json" : firebaseCredentialsPath;
    }
}
