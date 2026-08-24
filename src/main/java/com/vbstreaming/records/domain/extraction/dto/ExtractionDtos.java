package com.vbstreaming.records.domain.extraction.dto;

import java.time.Instant;
import java.util.List;

public final class ExtractionDtos {
    private ExtractionDtos() { }

    public record Candidate(String title, String subject, Instant dueAt, List<String> needsReview) { }
    public record Response(List<Candidate> candidates, boolean requiresConfirmation, List<String> warnings) { }
}
