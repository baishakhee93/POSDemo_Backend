package com.pos.repository;

import com.pos.entity.MarketplaceOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MarketplaceOrderRepository extends JpaRepository<MarketplaceOrder, Long> {
    List<MarketplaceOrder> findAllByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<MarketplaceOrder> findByIdAndUserId(Long id, Long userId);
    Optional<MarketplaceOrder> findByOrderNumberAndUserId(String orderNumber, Long userId);
    Optional<MarketplaceOrder> findByUserIdAndClientOrderId(Long userId, String clientOrderId);
    List<MarketplaceOrder> findAllByOrderByCreatedAtDesc();
}
