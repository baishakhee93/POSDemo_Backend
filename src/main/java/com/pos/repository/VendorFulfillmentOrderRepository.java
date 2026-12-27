package com.pos.repository;

import com.pos.entity.VendorFulfillmentOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface VendorFulfillmentOrderRepository extends JpaRepository<VendorFulfillmentOrder, Long> {
    List<VendorFulfillmentOrder> findAllByStoreIdOrderByCreatedAtDesc(Long storeId);
    Optional<VendorFulfillmentOrder> findByIdAndStoreId(Long id, Long storeId);
}
