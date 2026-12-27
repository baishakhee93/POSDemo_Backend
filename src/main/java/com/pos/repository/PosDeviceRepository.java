package com.pos.repository;

import com.pos.entity.PosDevice;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PosDeviceRepository extends JpaRepository<PosDevice, Long> {
    Optional<PosDevice> findByDeviceUuid(String deviceUuid);
}
