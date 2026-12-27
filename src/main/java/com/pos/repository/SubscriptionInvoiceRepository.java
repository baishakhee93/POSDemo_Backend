package com.pos.repository;

import com.pos.entity.SubscriptionInvoice;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SubscriptionInvoiceRepository extends JpaRepository<SubscriptionInvoice, Long> {
    List<SubscriptionInvoice> findAllBySubscriptionIdOrderByIssuedAtDesc(Long subscriptionId);
}
