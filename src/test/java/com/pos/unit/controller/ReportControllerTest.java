package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.*;
import com.pos.repository.*;
import com.pos.service.ProductService;
import com.pos.service.ReportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportControllerTest {

    @Mock private ReportService reportService;
    @Mock private ProductService productService;
    @Mock private PosOrderRepository orderRepository;
    @Mock private StockMovementRepository movementRepository;
    @Mock private PurchaseOrderRepository poRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private PaymentTransactionRepository paymentRepository;
    @Mock private ProductReturnRepository returnRepository;

    @InjectMocks
    private ReportController controller;

    @Test
    void profitLossGstAndExportReportsWork() {
        PosOrder o = new PosOrder();
        o.setOrderNumber("POS-1");
        o.setStatus(OrderStatus.COMPLETED);
        o.setPaymentMethod(PaymentMethod.CASH);
        o.setTotalAmount(new BigDecimal("118.00"));
        o.setTaxAmount(new BigDecimal("18.00"));
        o.setCgstAmount(new BigDecimal("9.00"));
        o.setSgstAmount(new BigDecimal("9.00"));
        ReflectionTestUtils.setField(o, "createdAt", Instant.now());

        Expense exp = new Expense();
        exp.setAmount(new BigDecimal("18.00"));

        when(orderRepository.findAll()).thenReturn(List.of(o));
        when(expenseRepository.findAll()).thenReturn(List.of(exp));

        var pl = controller.profitLoss();
        assertThat((BigDecimal) pl.get("netProfit")).isEqualByComparingTo("100.00");

        var gst = controller.gstReport();
        assertThat((BigDecimal) gst.get("cgst")).isEqualByComparingTo("9.00");
        assertThat((BigDecimal) gst.get("sgst")).isEqualByComparingTo("9.00");

        var csv = controller.exportCsv();
        assertThat(csv.getBody()).contains("POS-1");
    }
}
