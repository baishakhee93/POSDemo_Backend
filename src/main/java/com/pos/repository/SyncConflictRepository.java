package com.pos.repository;

import com.pos.entity.SyncConflict;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SyncConflictRepository extends JpaRepository<SyncConflict, Long> {
    List<SyncConflict> findAllByStatusOrderByCreatedAtDesc(String status);
}
