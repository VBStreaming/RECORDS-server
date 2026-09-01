package com.vbstreaming.records.domain.extraction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class OpenAiActualCostMetricsTest {
    @Test
    void separatesMonthAndCreditGrantCostsAndPredictsExhaustion() throws Exception {
        var response = new ObjectMapper().readTree("""
                {"data":[
                  {"start_time":100,"results":[{"amount":{"value":0.01,"currency":"usd"}}]},
                  {"start_time":200,"results":[{"amount":{"value":0.023,"currency":"usd"}}]},
                  {"start_time":300,"results":[]}
                ]}
                """);

        var totals = OpenAiActualCostMetrics.sumUsd(response, 200, 100);
        assertEquals(0.023, totals.monthToDateUsd(), 0.0000001);
        assertEquals(0.033, totals.creditConsumedUsd(), 0.0000001);
        assertEquals(OpenAiActualCostMetrics.AlertLevel.FORECAST,
                OpenAiActualCostMetrics.alertLevel(1.0, 5.0, 0.99, 900));
        assertEquals(OpenAiActualCostMetrics.AlertLevel.WARNING,
                OpenAiActualCostMetrics.alertLevel(4.0, 5.0, 3.99, 900));
        assertEquals(OpenAiActualCostMetrics.AlertLevel.CRITICAL,
                OpenAiActualCostMetrics.alertLevel(4.75, 5.0, 4.74, 900));
        assertEquals("63ff184f36b8b389c9579577e9b849bd26bd1b509d1dbe4c3c1080a3f11a5f1a",
                OpenAiActualCostMetrics.hmacV2("secret", "1700000000", "{\"level\":\"WARNING\"}"));
    }
}
