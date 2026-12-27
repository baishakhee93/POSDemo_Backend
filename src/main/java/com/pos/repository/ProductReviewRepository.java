package com.pos.repository;

import com.pos.entity.ProductReview;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {
    boolean existsByUserIdAndProductId(Long userId, Long productId);
    List<ProductReview> findAllByProductIdOrderByCreatedAtDesc(Long productId);
}
