package com.pos.repository;

import com.pos.entity.VendorPayout;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface VendorPayoutRepository extends JpaRepository<VendorPayout, Long> {
    List<VendorPayout> findAllByStoreIdOrderByCreatedAtDesc(Long storeId);
    List<VendorPayout> findAllByOrderByCreatedAtDesc();
    List<VendorPayout> findAllByStatusIgnoreCaseOrderByCreatedAtDesc(String status);
    List<VendorPayout> findAllByStoreIdAndStatusIgnoreCaseOrderByCreatedAtDesc(Long storeId, String status);
}
