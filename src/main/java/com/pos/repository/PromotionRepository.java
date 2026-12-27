package com.pos.repository;

import com.pos.entity.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PromotionRepository extends JpaRepository<Promotion, Long> {
    List<Promotion> findAllByActiveTrue();
    Optional<Promotion> findByCouponCodeIgnoreCaseAndActiveTrue(String couponCode);
}
