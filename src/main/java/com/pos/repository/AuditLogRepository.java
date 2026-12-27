package com.pos.repository;

import com.pos.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    Page<AuditLog> findAllByUserId(Long userId, Pageable pageable);
    Page<AuditLog> findAllByStoreId(Long storeId, Pageable pageable);
}
