package com.vbstreaming.records.domain.extraction.service;

import com.vbstreaming.records.domain.notification.service.WebPushService;
import com.vbstreaming.records.domain.user.repository.UserRepository;
import com.vbstreaming.records.global.config.RecordsProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@Slf4j
class OpenAiActualCostMetrics {
    private static final String COSTS_URL = "https://api.openai.com/v1/organization/costs";

    private final String adminApiKey;
    private final double creditLimitUsd;
    private final LocalDate creditStartDate;
    private final String creditAlertEmail;
    private final String hermesWebhookUrl;
    private final String hermesWebhookSecret;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final UserRepository users;
    private final Optional<WebPushService> webPushService;
    private final AtomicReference<Double> monthToDateUsd = new AtomicReference<>(Double.NaN);
    private final AtomicReference<Double> creditConsumedUsd = new AtomicReference<>(Double.NaN);
    private final AtomicLong lastSyncTimestamp = new AtomicLong();
    private final Counter syncFailures;
    private double previousCreditConsumedUsd = Double.NaN;
    private long previousCreditSyncTimestamp;
    private AlertLevel sentAlertLevel = AlertLevel.NORMAL;

    OpenAiActualCostMetrics(RecordsProperties properties, ObjectMapper objectMapper, MeterRegistry registry,
                            UserRepository users, Optional<WebPushService> webPushService) {
        this.adminApiKey = properties.openaiAdminApiKey();
        this.creditLimitUsd = properties.openaiCreditLimitUsd();
        this.creditStartDate = properties.openaiCreditStartDate().isBlank()
                ? null : LocalDate.parse(properties.openaiCreditStartDate());
        this.creditAlertEmail = properties.openaiCreditAlertEmail();
        this.hermesWebhookUrl = properties.hermesWebhookUrl();
        this.hermesWebhookSecret = properties.hermesWebhookSecret();
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.users = users;
        this.webPushService = webPushService;
        Gauge.builder("records.openai.actual.cost", monthToDateUsd, AtomicReference::get)
                .description("OpenAI organization month-to-date billed cost")
                .tags("currency", "usd", "period", "month_to_date")
                .register(registry);
        Gauge.builder("records.openai.credit.consumed", creditConsumedUsd, AtomicReference::get)
                .description("OpenAI organization billed cost since the configured credit grant start date")
                .tags("currency", "usd")
                .register(registry);
        Gauge.builder("records.openai.actual.cost.last.sync.timestamp", lastSyncTimestamp, AtomicLong::get)
                .description("Last successful OpenAI actual cost sync timestamp")
                .baseUnit("seconds")
                .register(registry);
        Gauge.builder("records.openai.credit.limit", properties, RecordsProperties::openaiCreditLimitUsd)
                .description("Configured OpenAI organization credit limit")
                .tags("currency", "usd")
                .register(registry);
        this.syncFailures = Counter.builder("records.openai.actual.cost.sync.failures")
                .description("Failed OpenAI actual cost syncs")
                .register(registry);
    }

    @Scheduled(initialDelayString = "PT10S", fixedDelayString = "PT15M")
    void refresh() {
        if (adminApiKey.isBlank()) {
            return;
        }

        Instant now = Instant.now();
        long monthStart = YearMonth.now(ZoneOffset.UTC).atDay(1).atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        long creditStart = creditStartDate == null ? monthStart : creditStartDate.atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        long queryStart = Math.min(monthStart, creditStart);
        URI uri = URI.create(COSTS_URL + "?start_time=" + queryStart + "&end_time=" + now.getEpochSecond() + "&limit=180");
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + adminApiKey)
                .header("Content-Type", "application/json")
                .GET()
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("OpenAI Costs API returned HTTP " + response.statusCode());
            }
            CostTotals totals = sumUsd(objectMapper.readTree(response.body()), monthStart, creditStart);
            monthToDateUsd.set(totals.monthToDateUsd());
            creditConsumedUsd.set(creditStartDate == null ? Double.NaN : totals.creditConsumedUsd());
            lastSyncTimestamp.set(now.getEpochSecond());
            if (creditStartDate != null) alertIfNeeded(totals.creditConsumedUsd(), now);
            log.info("OpenAI actual organization cost synced monthToDateUsd={} creditConsumedUsd={}",
                    formatUsd(totals.monthToDateUsd()), formatUsd(totals.creditConsumedUsd()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            recordFailure(exception);
        } catch (Exception exception) {
            recordFailure(exception);
        }
    }

    static CostTotals sumUsd(JsonNode response, long monthStart, long creditStart) {
        JsonNode buckets = response.get("data");
        if (buckets == null || !buckets.isArray()) {
            throw new IllegalArgumentException("OpenAI Costs API response has no data array");
        }

        double monthToDate = 0;
        double creditConsumed = 0;
        for (JsonNode bucket : buckets) {
            long bucketStart = bucket.path("start_time").asLong();
            JsonNode results = bucket.get("results");
            if (results == null || !results.isArray()) {
                continue;
            }
            for (JsonNode result : results) {
                JsonNode amount = result.get("amount");
                if (amount != null && "usd".equals(amount.path("currency").asString())) {
                    double value = amount.path("value").asDouble();
                    if (bucketStart >= monthStart) monthToDate += value;
                    if (bucketStart >= creditStart) creditConsumed += value;
                }
            }
        }
        return new CostTotals(monthToDate, creditConsumed);
    }

    static AlertLevel alertLevel(double consumed, double limit, double previousConsumed, long elapsedSeconds) {
        if (limit <= 0 || consumed < 0 || Double.isNaN(consumed)) return AlertLevel.NORMAL;
        if (consumed >= limit * 0.95) return AlertLevel.CRITICAL;
        if (consumed >= limit * 0.80) return AlertLevel.WARNING;
        if (!Double.isNaN(previousConsumed) && elapsedSeconds > 0 && consumed > previousConsumed) {
            double secondsUntilExhausted = (limit - consumed) / ((consumed - previousConsumed) / elapsedSeconds);
            if (secondsUntilExhausted <= Duration.ofDays(7).toSeconds()) return AlertLevel.FORECAST;
        }
        return AlertLevel.NORMAL;
    }

    private void alertIfNeeded(double consumed, Instant now) {
        if (consumed < previousCreditConsumedUsd) sentAlertLevel = AlertLevel.NORMAL;
        AlertLevel level = alertLevel(consumed, creditLimitUsd, previousCreditConsumedUsd,
                now.getEpochSecond() - previousCreditSyncTimestamp);
        previousCreditConsumedUsd = consumed;
        previousCreditSyncTimestamp = now.getEpochSecond();
        if (level.ordinal() <= sentAlertLevel.ordinal()) return;

        String message = switch (level) {
            case FORECAST -> "현재 사용 속도면 7일 안에 OpenAI 크레딧이 소진될 수 있습니다.";
            case WARNING -> "OpenAI 크레딧을 80% 이상 사용했습니다.";
            case CRITICAL -> "OpenAI 크레딧을 95% 이상 사용했습니다.";
            default -> "";
        } + " $" + formatUsd(consumed) + " / $" + formatUsd(creditLimitUsd) + " 사용 중입니다.";
        boolean delivered = sendHermesAlert(level, consumed, message) || sendWebPushAlert(level, message);
        if (delivered) {
            sentAlertLevel = level;
            log.info("OpenAI credit alert delivered level={}", level);
        } else {
            log.warn("OpenAI credit alert delivery unavailable level={}", level);
        }
    }

    private boolean sendHermesAlert(AlertLevel level, double consumed, String message) {
        if (hermesWebhookUrl.isBlank() || hermesWebhookSecret.isBlank()) return false;
        try {
            String body = objectMapper.writeValueAsString(Map.of(
                    "event_type", "openai_credit_alert",
                    "level", level.name(),
                    "usedUsd", formatUsd(consumed),
                    "limitUsd", formatUsd(creditLimitUsd),
                    "message", message));
            String timestamp = Long.toString(Instant.now().getEpochSecond());
            HttpRequest request = HttpRequest.newBuilder(URI.create(hermesWebhookUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("X-Webhook-Timestamp", timestamp)
                    .header("X-Webhook-Signature-V2", hmacV2(hermesWebhookSecret, timestamp, body))
                    .header("X-Request-ID", "openai-credit-" + level.name().toLowerCase(Locale.ROOT))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() / 100 == 2) return true;
            log.warn("Hermes credit alert delivery failed with HTTP {}", response.statusCode());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            log.warn("Hermes credit alert delivery failed: {}", exception.getMessage());
        }
        return false;
    }

    private boolean sendWebPushAlert(AlertLevel level, String message) {
        if (creditAlertEmail.isBlank()) return false;
        return users.findByEmail(creditAlertEmail)
                .map(user -> webPushService.map(push -> push.send(user.getId(),
                        "openai-credit-" + level.name().toLowerCase(Locale.ROOT),
                        "OpenAI 크레딧 소진 경고", message)).orElse(false))
                .orElse(false);
    }

    static String hmacV2(String secret, String timestamp, String body) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));
    }

    private static String formatUsd(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private void recordFailure(Exception exception) {
        syncFailures.increment();
        log.warn("OpenAI actual cost sync failed: {}", exception.getMessage());
    }

    record CostTotals(double monthToDateUsd, double creditConsumedUsd) { }

    enum AlertLevel { NORMAL, FORECAST, WARNING, CRITICAL }
}
