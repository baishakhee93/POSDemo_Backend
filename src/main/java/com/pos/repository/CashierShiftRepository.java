package com.pos.repository;

import com.pos.entity.CashierShift;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CashierShiftRepository extends JpaRepository<CashierShift, Long> {
    Optional<CashierShift> findFirstByStatusOrderByOpenedAtDesc(String status);
}
