package com.pos.repository;

import com.pos.entity.MarketplaceOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MarketplaceOrderItemRepository extends JpaRepository<MarketplaceOrderItem, Long> {
    List<MarketplaceOrderItem> findAllByFulfillmentId(Long fulfillmentId);
}
