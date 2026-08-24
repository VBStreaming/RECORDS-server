package com.vbstreaming.records.domain.notification.repository;

import com.vbstreaming.records.domain.notification.entity.NotificationPreference;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference, UUID> { }
