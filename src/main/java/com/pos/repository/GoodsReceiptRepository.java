package com.pos.repository;

import com.pos.entity.GoodsReceipt;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface GoodsReceiptRepository extends JpaRepository<GoodsReceipt, Long> {
    List<GoodsReceipt> findAllByPurchaseOrderIdOrderByReceivedAtDesc(Long purchaseOrderId);
}
