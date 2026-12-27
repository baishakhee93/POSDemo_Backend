package com.pos.repository;

import com.pos.entity.Cart;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Long> {
    List<Cart> findAllByStatusOrderByCreatedAtDesc(String status);
    Optional<Cart> findFirstByUserIdAndStatusOrderByCreatedAtDesc(Long userId, String status);
}
