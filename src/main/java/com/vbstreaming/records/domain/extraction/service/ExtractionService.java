package com.vbstreaming.records.domain.extraction.service;

import com.vbstreaming.records.domain.extraction.dto.ExtractionDtos;
import com.vbstreaming.records.global.config.RecordsProperties;
import com.vbstreaming.records.global.exception.Errors;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonSchemaLocalValidation;
import com.openai.errors.RateLimitException;
import com.openai.models.Reasoning;
import com.openai.models.ReasoningEffort;
import com.openai.models.responses.EasyInputMessage;
import com.openai.models.responses.ResponseInputContent;
import com.openai.models.responses.ResponseInputImage;
import com.openai.models.responses.ResponseInputItem;
import com.openai.models.responses.ResponseInputText;
import com.openai.models.responses.StructuredResponse;
import com.openai.models.responses.StructuredResponseCreateParams;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

@Service
public class ExtractionService {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final ImagePreprocessor preprocessor;
    private final RecordsProperties properties;
    private final OpenAiUsageMetrics usageMetrics;
    private final OpenAIClient client;
    private final AtomicInteger requestCount = new AtomicInteger();

    public ExtractionService(ImagePreprocessor preprocessor, RecordsProperties properties, OpenAiUsageMetrics usageMetrics) {
        this.preprocessor = preprocessor;
        this.properties = properties;
        this.usageMetrics = usageMetrics;
        this.client = properties.aiExtractionEnabled()
                && properties.openaiApiKey() != null
                && !properties.openaiApiKey().isBlank()
                ? OpenAIOkHttpClient.builder()
                        .apiKey(properties.openaiApiKey())
                        .maxRetries(0)
                        .timeout(java.time.Duration.ofSeconds(20))
                        .build()
                : null;
    }

    public ExtractionDtos.Response extract(byte[] bytes, String contentType) {
        byte[] sanitized = preprocessor.prepare(bytes, contentType);
        if (client == null) {
            throw Errors.extractionDisabled();
        }
        if (requestCount.incrementAndGet() > properties.openaiMaxRequests()) {
            usageMetrics.recordRejection("local_limit");
            throw Errors.rateLimited();
        }
        long startedAtNanos = System.nanoTime();
        try {
            String image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(sanitized);
            EasyInputMessage input = EasyInputMessage.builder()
                    .role(EasyInputMessage.Role.USER)
                    .contentOfResponseInputMessageContentList(List.of(
                            ResponseInputContent.ofInputText(ResponseInputText.builder()
                                    .text("사진에서 보이는 과제 정보를 최대 5개 추출하세요. 오늘은 Asia/Seoul 기준 "
                                            + LocalDate.now(SEOUL) + "입니다. 같은 화면의 과목명, 과제명, 날짜와 시간은 한 과제로 묶으세요."
                                            + " subject는 과목명, title은 해야 할 일의 이름입니다. 날짜나 '까지' 문구를 title로 쓰지 마세요."
                                            + " 날짜 범위는 마지막 날짜와 시간을 마감으로 사용하고, 생략된 연도는 오늘 날짜에서 추론하세요."
                                            + " dueAt은 +09:00 오프셋을 포함한 ISO 8601로 반환하세요.")
                                    .build()),
                            ResponseInputContent.ofInputImage(ResponseInputImage.builder()
                                    .detail(ResponseInputImage.Detail.of(properties.openaiImageDetail()))
                                    .imageUrl(image)
                                    .build())))
                    .build();
            StructuredResponseCreateParams<AiPayload> params = StructuredResponseCreateParams.<AiPayload>builder()
                    .model(properties.openaiModel())
                    .instructions("제공된 사진의 과제만 추출하세요. 불명확한 값은 null로 두고 needsReview에 넣으세요. 과제를 저장하지 마세요."
                            + " subject는 과목명 문자열로 반환하세요.")
                    .inputOfResponse(List.of(ResponseInputItem.ofEasyInputMessage(input)))
                    .text(AiPayload.class, JsonSchemaLocalValidation.YES)
                    .reasoning(Reasoning.builder().effort(ReasoningEffort.MINIMAL).build())
                    .maxOutputTokens(properties.openaiMaxOutputTokens())
                    .store(false)
                    .build();
            StructuredResponse<AiPayload> response = client.responses().create(params);
            response.usage().ifPresent(usageMetrics::recordUsage);
            AiPayload payload = response.output().stream()
                    .filter(item -> item.isMessage())
                    .findFirst()
                    .flatMap(item -> item.asMessage().content().stream()
                            .filter(content -> content.isOutputText())
                            .findFirst()
                            .map(content -> content.asOutputText()))
                    .orElseThrow(Errors::extractionFailed);
            ExtractionDtos.Response result = toResponse(payload);
            usageMetrics.recordSuccess(startedAtNanos, result.candidates().size());
            return result;
        } catch (RateLimitException ex) {
            usageMetrics.recordFailure(startedAtNanos, "rate_limit");
            throw Errors.rateLimited();
        } catch (RuntimeException ex) {
            usageMetrics.recordFailure(startedAtNanos, "failed");
            if (ex instanceof com.vbstreaming.records.global.exception.ApplicationException app) throw app;
            throw Errors.extractionFailed();
        }
    }

    @PreDestroy
    void closeClient() {
        if (client != null) client.close();
    }

    private ExtractionDtos.Response toResponse(AiPayload payload) {
        List<ExtractionDtos.Candidate> candidates = new ArrayList<>();
        if (payload.candidates() != null) {
            for (AiCandidate candidate : payload.candidates().stream().limit(5).toList()) {
                String title = blankToNull(candidate.title());
                String subject = parseSubject(candidate.subject());
                Instant dueAt = parseInstant(candidate.dueAt());
                if (title == null && subject == null && dueAt == null) continue;
                List<String> review = new ArrayList<>();
                Set<String> modelReview = candidate.needsReview() == null ? Set.of() : new HashSet<>(candidate.needsReview());
                if (title == null) review.add("title");
                if (subject == null) review.add("subject");
                if (dueAt == null) review.add("dueAt");
                for (String field : List.of("title", "subject", "dueAt")) {
                    if (modelReview.contains(field) && !review.contains(field)) review.add(field);
                }
                candidates.add(new ExtractionDtos.Candidate(title, subject, dueAt, List.copyOf(review)));
            }
        }
        List<String> warnings = payload.warnings() == null ? List.of() : payload.warnings().stream()
                .map(ExtractionService::blankToNull).filter(value -> value != null).limit(5).toList();
        return new ExtractionDtos.Response(List.copyOf(candidates), true, warnings);
    }

    private static String blankToNull(String value) { return value == null || value.trim().isEmpty() ? null : value.trim(); }
    private static String parseSubject(String value) {
        String normalized = blankToNull(value);
        return normalized != null && normalized.length() <= 20 ? normalized : null;
    }
    private static Instant parseInstant(String value) {
        try { return value == null ? null : OffsetDateTime.parse(value).toInstant(); }
        catch (RuntimeException ex) { return null; }
    }

    public record AiPayload(List<AiCandidate> candidates, List<String> warnings) { }
    public record AiCandidate(String title, String subject, String dueAt, List<String> needsReview) { }
}
