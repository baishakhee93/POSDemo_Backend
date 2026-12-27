package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.PaymentMethod;
import com.pos.entity.PaymentRefund;
import com.pos.entity.PaymentTransaction;
import com.pos.repository.PaymentRefundRepository;
import com.pos.repository.PaymentTransactionRepository;
import com.pos.service.PaymentProviderAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock private PaymentTransactionRepository paymentRepository;
    @Mock private PaymentRefundRepository refundRepository;

    @InjectMocks
    private PaymentController controller;

    @Test
    void splitPaymentPaytmWebhookAndReconciliationWork() {
        ReflectionTestUtils.setField(controller, "providerAdapters", List.<PaymentProviderAdapter>of());
        when(paymentRepository.save(any(PaymentTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        var splitRes = controller.recordSplit(new PaymentController.SplitPaymentRequest(
                1L,
                List.of(
                        new PaymentController.SplitPart(PaymentMethod.CASH, new BigDecimal("5.00")),
                        new PaymentController.SplitPart(PaymentMethod.UPI, new BigDecimal("10.00"))
                )
        ));
        assertThat(splitRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(splitRes.getBody()).hasSize(2);

        PaymentTransaction tx = new PaymentTransaction();
        tx.setMethod(PaymentMethod.PAYTM);
        tx.setAmount(new BigDecimal("25.00"));
        tx.setStatus("PENDING");
        tx.setProviderReference("TXN-999");
        when(paymentRepository.findAll()).thenReturn(List.of(tx));

        controller.paytmWebhook(Map.of("ORDERID", "TXN-999", "STATUS", "TXN_SUCCESS"));
        assertThat(tx.getStatus()).isEqualTo("SUCCESS");

        var recon = controller.reconciliation();
        assertThat(recon).containsEntry("totalTransactions", 1);

        when(paymentRepository.findById(1L)).thenReturn(Optional.of(tx));
        when(refundRepository.save(any(PaymentRefund.class))).thenAnswer(inv -> inv.getArgument(0));
        var refund = controller.refund(1L, new PaymentController.PaymentRefundRequest(new BigDecimal("25.00"), "Cancelled"));
        assertThat(refund.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(tx.getStatus()).isEqualTo("REFUNDED");
    }
}
