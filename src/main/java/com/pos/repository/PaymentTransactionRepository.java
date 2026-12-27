package com.pos.repository;

import com.pos.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    List<PaymentTransaction> findAllByOrderId(Long orderId);
    Optional<PaymentTransaction> findByOrderIdAndProviderReference(Long orderId, String providerReference);
}
