package com.vbstreaming.records.domain.assignment.repository;

import com.vbstreaming.records.domain.assignment.entity.AssignmentShare;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentShareRepository extends JpaRepository<AssignmentShare, UUID> {
    Optional<AssignmentShare> findByTokenHash(String tokenHash);
    Optional<AssignmentShare> findByAssignmentIdAndRevokedAtIsNull(UUID assignmentId);
}
