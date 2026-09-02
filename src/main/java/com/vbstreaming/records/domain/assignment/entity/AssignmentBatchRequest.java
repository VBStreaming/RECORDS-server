package com.vbstreaming.records.domain.assignment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "assignment_batch_requests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssignmentBatchRequest {
    @Id @UuidGenerator private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(name = "idempotency_key", nullable = false, length = 128) private String idempotencyKey;
    @Column(name = "extraction_batch_id", nullable = false, length = 100) private String extractionBatchId;
    @Column(name = "assignment_ids", nullable = false, columnDefinition = "TEXT") private String assignmentIds;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    public AssignmentBatchRequest(UUID userId, String idempotencyKey, String extractionBatchId,
                                  String assignmentIds, Instant createdAt) {
        this.userId = userId;
        this.idempotencyKey = idempotencyKey;
        this.extractionBatchId = extractionBatchId;
        this.assignmentIds = assignmentIds;
        this.createdAt = createdAt;
    }
}
