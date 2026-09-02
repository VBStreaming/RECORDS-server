package com.vbstreaming.records.domain.extraction.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public final class ExtractionDtos {
    private ExtractionDtos() { }

    public record Confidence(Double title, Double subject, Double startDate, Double dueDate, Double dueTime) { }

    public record Assignment(UUID assignmentId, int sourceOrder, String title, String subject,
                             LocalDate startDate, LocalDate dueDate, LocalTime dueTime, String sourceText,
                             Confidence confidence, boolean needsReview, List<String> warnings,
                             String possibleDuplicateOf) { }

    public record ImageResult(String imageId, int imageIndex, String status, List<Assignment> assignments,
                              String errorMessage) { }

    public record Summary(int totalImages, int completedImages, int failedImages, int totalAssignments) { }

    public record Response(String extractionBatchId, LocalDate referenceDate, String timezone,
                           List<ImageResult> images, Summary summary) { }
}
