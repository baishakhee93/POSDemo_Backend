package com.pos.repository;

import com.pos.entity.DiscountRule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface DiscountRuleRepository extends JpaRepository<DiscountRule, Long> {
    Optional<DiscountRule> findByCodeIgnoreCaseAndActiveTrue(String code);
}
