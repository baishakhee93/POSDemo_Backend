package com.pos.repository;

import com.pos.entity.PosTerminal;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PosTerminalRepository extends JpaRepository<PosTerminal, Long> {
    Optional<PosTerminal> findByTerminalCodeIgnoreCase(String terminalCode);
    boolean existsByTerminalCodeIgnoreCase(String terminalCode);
    List<PosTerminal> findAllByDeviceId(Long deviceId);
}
