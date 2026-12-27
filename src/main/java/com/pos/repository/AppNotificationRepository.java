package com.pos.repository;

import com.pos.entity.AppNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AppNotificationRepository extends JpaRepository<AppNotification, Long> {
    long countByReadFlagFalse();
    List<AppNotification> findAllByOrderByCreatedAtDesc();
    List<AppNotification> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    long countByUserIdAndReadFlagFalse(Long userId);
    Optional<AppNotification> findByIdAndUserId(Long id, Long userId);
}
