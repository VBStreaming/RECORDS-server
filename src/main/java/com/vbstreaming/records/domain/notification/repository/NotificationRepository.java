package com.vbstreaming.records.domain.notification.repository;

import com.vbstreaming.records.domain.notification.entity.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Notification> findTop100ByDeliveredAtIsNullAndScheduledAtLessThanEqualOrderByScheduledAtAsc(Instant now);

    List<Notification> findByUserIdAndDeliveredAtIsNotNullOrderByCreatedAtDesc(UUID userId, Pageable pageable);
    List<Notification> findByUserIdAndDeliveredAtIsNotNullAndReadAtIsNullOrderByCreatedAtDesc(UUID userId);
    Optional<Notification> findByIdAndUserIdAndDeliveredAtIsNotNull(UUID id, UUID userId);
    long countByUserIdAndDeliveredAtIsNotNullAndReadAtIsNull(UUID userId);
    long countByDeliveredAtIsNull();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Notification n where n.assignmentId = :assignmentId and n.deliveredAt is null")
    int deletePendingByAssignmentId(@Param("assignmentId") UUID assignmentId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from Notification n where n.userId = :userId and n.deliveredAt is null")
    int deletePendingByUserId(@Param("userId") UUID userId);
}
