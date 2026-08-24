package com.vbstreaming.records.domain.assignment.repository;

import com.vbstreaming.records.domain.assignment.entity.Assignment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {
    Optional<Assignment> findByIdAndUserId(UUID id, UUID userId);
    List<Assignment> findByUserIdAndDueAtGreaterThanEqualAndDueAtLessThan(UUID userId, Instant from, Instant to);
    long countByUserIdAndCompletedAtIsNull(UUID userId);
    Optional<Assignment> findFirstByUserIdAndCompletedAtIsNullAndDueAtBeforeOrderByDueAtDescIdAsc(UUID userId, Instant now);
    Optional<Assignment> findFirstByUserIdAndCompletedAtIsNullAndDueAtGreaterThanEqualOrderByDueAtAscIdAsc(UUID userId, Instant now);
    List<Assignment> findByUserIdAndCompletedAtIsNullAndDueAtAfter(UUID userId, Instant now);
}
