package com.pos.repository;

import com.pos.entity.CashMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CashMovementRepository extends JpaRepository<CashMovement, Long> {
    List<CashMovement> findAllByShiftIdOrderByCreatedAtDesc(Long shiftId);
}
