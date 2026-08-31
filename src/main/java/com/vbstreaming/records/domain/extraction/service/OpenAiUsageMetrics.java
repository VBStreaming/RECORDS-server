package com.vbstreaming.records.domain.extraction.service;

import com.openai.models.responses.ResponseUsage;
import com.vbstreaming.records.global.config.RecordsProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
class OpenAiUsageMetrics {
    private static final double ONE_MILLION = 1_000_000d;

    private final RecordsProperties properties;
    private final String model;
    private final MeterRegistry registry;
    private final Counter calls;
    private final Counter inputTokens;
    private final Counter cachedInputTokens;
    private final Counter outputTokens;
    private final Counter reasoningTokens;
    private final Counter estimatedCostUsd;
    private final Counter estimatedCostKrw;
    private final Timer duration;
    private final DistributionSummary candidates;

    OpenAiUsageMetrics(RecordsProperties properties, MeterRegistry registry) {
        this.properties = properties;
        this.model = properties.openaiModel();
        this.registry = registry;
        this.calls = Counter.builder("records.openai.calls").description("OpenAI extraction API calls")
                .tag("model", model).register(registry);
        this.inputTokens = tokenCounter("input");
        this.cachedInputTokens = tokenCounter("cached_input");
        this.outputTokens = tokenCounter("output");
        this.reasoningTokens = tokenCounter("reasoning");
        this.estimatedCostUsd = costCounter("usd");
        this.estimatedCostKrw = costCounter("krw");
        this.duration = Timer.builder("records.openai.duration").description("OpenAI extraction latency")
                .tag("model", model).publishPercentileHistogram()
                .serviceLevelObjectives(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(20))
                .register(registry);
        this.candidates = DistributionSummary.builder("records.openai.candidates")
                .description("Assignment candidates returned per extraction").tag("model", model).register(registry);
    }

    void recordUsage(ResponseUsage usage) {
        long input = usage.inputTokens();
        long cached = Math.min(input, safeCachedTokens(usage));
        long output = usage.outputTokens();
        long reasoning = safeReasoningTokens(usage);
        double usd = ((input - cached) * properties.openaiInputUsdPerMillion()
                + cached * properties.openaiCachedInputUsdPerMillion()
                + output * properties.openaiOutputUsdPerMillion()) / ONE_MILLION;
        double krw = usd * properties.usdKrwRate();

        inputTokens.increment(input);
        cachedInputTokens.increment(cached);
        outputTokens.increment(output);
        reasoningTokens.increment(reasoning);
        estimatedCostUsd.increment(usd);
        estimatedCostKrw.increment(krw);
        log.info("OpenAI usage model={} inputTokens={} cachedInputTokens={} outputTokens={} reasoningTokens={} estimatedCostUsd={} estimatedCostKrw={}",
                model, input, cached, output, reasoning, String.format("%.8f", usd), String.format("%.4f", krw));
    }

    void recordSuccess(long startedAtNanos, int candidateCount) {
        calls.increment();
        duration.record(System.nanoTime() - startedAtNanos, TimeUnit.NANOSECONDS);
        candidates.record(candidateCount);
    }

    void recordFailure(long startedAtNanos, String reason) {
        calls.increment();
        duration.record(System.nanoTime() - startedAtNanos, TimeUnit.NANOSECONDS);
        registry.counter("records.openai.failures", "model", model, "reason", reason).increment();
    }

    void recordRejection(String reason) {
        registry.counter("records.openai.rejections", "model", model, "reason", reason).increment();
    }

    private Counter tokenCounter(String type) {
        return Counter.builder("records.openai.tokens").description("OpenAI tokens used by extraction")
                .tags("model", model, "type", type).register(registry);
    }

    private Counter costCounter(String currency) {
        return Counter.builder("records.openai.estimated.cost").description("Estimated OpenAI extraction cost")
                .tags("model", model, "currency", currency).register(registry);
    }

    private static long safeCachedTokens(ResponseUsage usage) {
        try {
            return Math.max(0, usage.inputTokensDetails().cachedTokens());
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private static long safeReasoningTokens(ResponseUsage usage) {
        try {
            return Math.max(0, usage.outputTokensDetails().reasoningTokens());
        } catch (RuntimeException ignored) {
            return 0;
        }
    }
}
