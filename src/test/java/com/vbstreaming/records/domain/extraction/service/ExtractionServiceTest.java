package com.vbstreaming.records.domain.extraction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.vbstreaming.records.domain.extraction.dto.ExtractionDtos;
import com.vbstreaming.records.global.config.RecordsProperties;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExtractionServiceTest {
    @Test
    void normalizesEveryAiAssignmentIntoOneImageResult() {
        RecordsProperties properties = mock(RecordsProperties.class);
        when(properties.aiExtractionEnabled()).thenReturn(false);
        ExtractionService service = new ExtractionService(mock(ImagePreprocessor.class), properties, mock(OpenAiUsageMetrics.class));
        ExtractionService.AiPayload payload = new ExtractionService.AiPayload(List.of(
                new ExtractionService.AiAssignment(0, "수학 문제집 32~35쪽", "수학", null, "2030-09-05", null, "수학 32~35쪽", null, false, List.of()),
                new ExtractionService.AiAssignment(1, "영어 단어 1단원", "영어", null, "2030-09-06", "18:00", "영어 1단원", null, false, List.of()),
                new ExtractionService.AiAssignment(2, "과학 보고서", "과학", "2030-09-03", "2030-09-09", null, "과학 9/3~9/9", null, false, List.of())
        ), List.of());

        ExtractionDtos.Response response = service.toResponse(payload, "batch-1", "image-1", 0);

        assertEquals("batch-1", response.extractionBatchId());
        assertEquals(1, response.images().size());
        assertEquals(3, response.images().get(0).assignments().size());
        assertEquals("2030-09-03", response.images().get(0).assignments().get(2).startDate().toString());
        assertNull(response.images().get(0).assignments().get(0).startDate());
        assertEquals(3, response.summary().totalAssignments());
    }

    @Test
    void marksMissingSubjectAndLowConfidenceAsNeedingReview() {
        RecordsProperties properties = mock(RecordsProperties.class);
        when(properties.aiExtractionEnabled()).thenReturn(false);
        ExtractionService service = new ExtractionService(mock(ImagePreprocessor.class), properties, mock(OpenAiUsageMetrics.class));
        ExtractionService.AiPayload payload = new ExtractionService.AiPayload(List.of(
                new ExtractionService.AiAssignment(0, "확인할 과제", null, null, "2030-09-05", null, "원문", 
                        new ExtractionService.AiConfidence(0.6, null, null, 0.9, null), false, List.of())
        ), List.of());

        ExtractionDtos.Assignment assignment = service.toResponse(payload, "batch-1", "image-1", 0)
                .images().get(0).assignments().get(0);

        assertTrue(assignment.needsReview());
        assertTrue(assignment.warnings().contains("과목이 불명확합니다."));
        assertTrue(assignment.warnings().contains("인식 신뢰도가 낮은 항목이 있습니다."));
    }
}
