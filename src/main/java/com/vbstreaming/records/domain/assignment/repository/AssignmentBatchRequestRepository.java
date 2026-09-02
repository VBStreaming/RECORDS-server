package com.vbstreaming.records.domain.assignment.repository;

import com.vbstreaming.records.domain.assignment.entity.AssignmentBatchRequest;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentBatchRequestRepository extends JpaRepository<AssignmentBatchRequest, UUID> {
    Optional<AssignmentBatchRequest> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);
}
