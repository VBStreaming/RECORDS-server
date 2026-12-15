package com.vbstreaming.records.domain.extraction.service;

import com.vbstreaming.records.domain.extraction.dto.ExtractionDtos;
import com.vbstreaming.records.global.config.RecordsProperties;
import com.vbstreaming.records.global.exception.Errors;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonSchemaLocalValidation;
import com.openai.errors.OpenAIServiceException;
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
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ExtractionService {
    private static final Logger log = LoggerFactory.getLogger(ExtractionService.class);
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
        return extract(bytes, contentType, UUID.randomUUID().toString(), UUID.randomUUID().toString(), 0);
    }

    public ExtractionDtos.Response extract(byte[] bytes, String contentType, String extractionBatchId,
                                           String imageId, int imageIndex) {
        byte[] sanitized = preprocessor.prepare(bytes, contentType);
        if (client == null) {
            throw Errors.extractionDisabled();
        }
        if (properties.openaiMaxRequests() > 0
                && requestCount.incrementAndGet() > properties.openaiMaxRequests()) {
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
                                    .text(prompt())
                                    .build()),
                            ResponseInputContent.ofInputImage(ResponseInputImage.builder()
                                    .detail(ResponseInputImage.Detail.of(properties.openaiImageDetail()))
                                    .imageUrl(image)
                                    .build())))
                    .build();
            StructuredResponseCreateParams<AiPayload> params = StructuredResponseCreateParams.<AiPayload>builder()
                    .model(properties.openaiModel())
                    .instructions("제공된 사진의 과제만 추출하세요. 사진 전체를 끝까지 확인하고 모든 과제를 assignments 배열에 반환하세요. "
                            + "각 과제의 title에는 과제의 핵심 제목이나 해야 할 일만 넣고, subject에는 과목명만 넣으세요. "
                            + "날짜·시간·평가일·제출일·주제 설명·반/번호·일정 메모·괄호 속 부가정보를 title에 넣지 말고 각각 dueDate, dueTime 또는 sourceText로 분리하세요. "
                            + "조 편성, 대기, 단순 일정 안내처럼 실제로 해야 할 일이 아닌 항목은 과제로 만들지 마세요. "
                            + "불명확한 값은 null로 두고 needsReview를 true로 설정하며 warnings에 이유를 적으세요. 과제를 저장하지 마세요.")
                    .inputOfResponse(List.of(ResponseInputItem.ofEasyInputMessage(input)))
                    .text(AiPayload.class, JsonSchemaLocalValidation.YES)
                    .reasoning(Reasoning.builder().effort(ReasoningEffort.of(properties.openaiReasoningEffort())).build())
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
            ExtractionDtos.Response result = toResponse(payload, extractionBatchId, imageId, imageIndex);
            usageMetrics.recordSuccess(startedAtNanos, result.summary().totalAssignments());
            return result;
        } catch (RateLimitException ex) {
            logOpenAiFailure(ex);
            usageMetrics.recordFailure(startedAtNanos, "rate_limit");
            throw Errors.rateLimited();
        } catch (RuntimeException ex) {
            logOpenAiFailure(ex);
            usageMetrics.recordFailure(startedAtNanos, "failed");
            if (ex instanceof com.vbstreaming.records.global.exception.ApplicationException app) throw app;
            throw Errors.extractionFailed();
        }
    }

    private static void logOpenAiFailure(RuntimeException ex) {
        if (ex instanceof com.vbstreaming.records.global.exception.ApplicationException) return;
        if (ex instanceof OpenAIServiceException service) {
            log.warn("OpenAI extraction failed: type={} status={} message={}", ex.getClass().getSimpleName(),
                    service.statusCode(), safeLogText(service.getMessage(), 500));
        } else {
            log.warn("OpenAI extraction failed: type={} message={}", ex.getClass().getName(),
                    safeLogText(ex.getMessage(), 300));
        }
    }

    private static String safeLogText(String value, int maxLength) {
        if (value == null) return "";
        String text = value.replaceAll("\\s+", " ").replaceAll("sk-[A-Za-z0-9_*.-]+", "sk-***").trim();
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    @PreDestroy
    void closeClient() {
        if (client != null) client.close();
    }

    ExtractionDtos.Response toResponse(AiPayload payload, String extractionBatchId, String imageId, int imageIndex) {
        List<ExtractionDtos.Assignment> assignments = new ArrayList<>();
        if (payload.assignments() != null) {
            int fallbackOrder = 0;
            for (AiAssignment candidate : payload.assignments()) {
                String title = blankToNull(candidate.title());
                String subject = parseSubject(candidate.subject());
                LocalDate startDate = parseDate(candidate.startDate());
                LocalDate dueDate = parseDate(candidate.dueDate());
                LocalTime dueTime = parseTime(candidate.dueTime());
                if (title == null && subject == null && dueDate == null) continue;
                List<String> warnings = candidate.warnings() == null ? new ArrayList<>() : new ArrayList<>(candidate.warnings().stream()
                        .map(ExtractionService::blankToNull).filter(value -> value != null).toList());
                boolean needsReview = Boolean.TRUE.equals(candidate.needsReview());
                if (title == null) { warnings.add("과제명이 불명확합니다."); needsReview = true; }
                if (subject == null) { warnings.add("과목이 불명확합니다."); needsReview = true; }
                if (dueDate == null) { warnings.add("마감일이 불명확합니다."); needsReview = true; }
                int sourceOrder = candidate.sourceOrder() == null ? fallbackOrder : Math.max(0, candidate.sourceOrder());
                ExtractionDtos.Confidence confidence = candidate.confidence() == null ? null : new ExtractionDtos.Confidence(
                        candidate.confidence().title(), candidate.confidence().subject(), candidate.confidence().startDate(),
                        candidate.confidence().dueDate(), candidate.confidence().dueTime());
                if (confidence != null && java.util.stream.Stream.of(confidence.title(), confidence.subject(), confidence.startDate(), confidence.dueDate(), confidence.dueTime())
                        .filter(Objects::nonNull).anyMatch(value -> value < 0.7)) {
                    warnings.add("인식 신뢰도가 낮은 항목이 있습니다.");
                    needsReview = true;
                }
                assignments.add(new ExtractionDtos.Assignment(UUID.randomUUID(), sourceOrder, title, subject, startDate, dueDate,
                        dueTime, blankToNull(candidate.sourceText()), confidence, needsReview, List.copyOf(warnings), null));
                fallbackOrder++;
            }
        }
        assignments.sort(java.util.Comparator.comparingInt(ExtractionDtos.Assignment::sourceOrder));
        int total = assignments.size();
        ExtractionDtos.ImageResult image = new ExtractionDtos.ImageResult(imageId, imageIndex,
                total == 0 ? "NO_ASSIGNMENTS" : "COMPLETED", List.copyOf(assignments), null);
        return new ExtractionDtos.Response(extractionBatchId, LocalDate.now(SEOUL), SEOUL.getId(), List.of(image),
                new ExtractionDtos.Summary(1, 1, 0, total));
    }

    private String prompt() {
        return "당신은 한국 학교의 칠판, 유인물, 알림장, 학급 게시판 사진에서 과제 정보를 구조화하는 이미지 분석기다. "
                + "오늘 날짜는 Asia/Seoul 기준 " + LocalDate.now(SEOUL) + "이다. "
                + "사진 전체를 확인하고 사진 안의 모든 과제를 assignments 배열의 별도 요소로 반환하라. 첫 번째 과제만 반환하거나 여러 과제를 합치지 마라. "
                + "번호, 글머리표, 표의 행, 과목 구역, 시각적으로 떨어진 해야 할 일은 각각 별도 과제다. 한 과제의 여러 줄은 하나로 합친다. "
                + "헤더·날짜 제목·메뉴명·단순 공지·조 편성·대기·일정 안내만 있는 항목은 과제로 만들지 않는다. 이미지에 없는 내용을 추측하지 않는다. "
                + "title은 짧은 핵심 과제명 또는 해야 할 일만 작성한다. title에 과목명, 평가일, 제출일, 날짜, 시간, 주제 설명, 반/번호, 장소, 괄호 속 일정 메모를 넣지 않는다. "
                + "예를 들어 '영어 듣기/말하기 수행평가: 직무 상황에서 도움을 요청하고 조언하는 역할극 (평가일 9월 9일)'은 "
                + "title='듣기/말하기 수행평가', subject='영어', dueDate='2026-09-09'처럼 날짜 값으로 분리한다. 주제 설명은 sourceText에만 보존한다. "
                + "subject는 사진에 명시된 과목명만 넣고 title이나 설명을 subject로 복사하지 않는다. 과목을 확실히 알 수 없으면 null이다. "
                + "날짜 하나는 dueDate, 명시된 기간의 앞/뒤 날짜는 startDate/dueDate로 반환한다. 시작일을 임의로 오늘로 만들지 않는다. "
                + "상대 날짜는 referenceDate와 Asia/Seoul을 기준으로 해석하고 확실하지 않으면 null과 warning을 반환한다. "
                + "날짜는 YYYY-MM-DD, 시간은 HH:mm이다. title은 해야 할 일, subject는 과목명이며 불확실하면 null이다. "
                + "confidence는 0~1, 필수 값이 없거나 불확실하면 needsReview=true다. 설명 없이 JSON만 반환한다.";
    }

    private static String blankToNull(String value) { return value == null || value.trim().isEmpty() ? null : value.trim(); }
    private static String parseSubject(String value) {
        String normalized = blankToNull(value);
        return normalized != null && normalized.length() <= 20 ? normalized : null;
    }
    private static LocalDate parseDate(String value) {
        try { return value == null ? null : LocalDate.parse(value); }
        catch (RuntimeException ex) { return null; }
    }
    private static LocalTime parseTime(String value) {
        try { return value == null ? null : LocalTime.parse(value); }
        catch (RuntimeException ex) { return null; }
    }

    public record AiPayload(List<AiAssignment> assignments, List<String> warnings) { }
    public record AiAssignment(Integer sourceOrder, String title, String subject, String startDate, String dueDate,
                               String dueTime, String sourceText, AiConfidence confidence, Boolean needsReview,
                               List<String> warnings) { }
    public record AiConfidence(Double title, Double subject, Double startDate, Double dueDate, Double dueTime) { }
}
