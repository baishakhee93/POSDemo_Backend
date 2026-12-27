package com.pos.repository;

import com.pos.entity.PaymentRefund;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, Long> {
    List<PaymentRefund> findAllByPaymentId(Long paymentId);
}
