package com.pos.repository;

import com.pos.entity.SyncCheckpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface SyncCheckpointRepository extends JpaRepository<SyncCheckpoint, Long> {
    Optional<SyncCheckpoint> findByDeviceId(Long deviceId);
}
