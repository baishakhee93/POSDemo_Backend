package com.pos.unit.service;

import com.pos.service.*;

import com.pos.dto.ReportDtos.DailySalesSummaryResponse;
import com.pos.entity.*;
import com.pos.repository.PosOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock private PosOrderRepository orderRepository;

    @InjectMocks
    private ReportService reportService;

    @Test
    void getDailySummaryAggregatesCompletedAndRefundedOrders() {
        Product p = new Product();
        p.setId(1L);

        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setProductName("Espresso");
        item.setProductSku("BEV-001");
        item.setQuantity(2);
        item.setLineTotal(new BigDecimal("7.00"));

        PosOrder completed = new PosOrder();
        completed.setStatus(OrderStatus.COMPLETED);
        completed.setPaymentMethod(PaymentMethod.CASH);
        completed.setSubtotal(new BigDecimal("7.00"));
        completed.setDiscountAmount(BigDecimal.ZERO);
        completed.setTaxAmount(new BigDecimal("0.35"));
        completed.setTotalAmount(new BigDecimal("7.35"));
        completed.addItem(item);

        PosOrder refunded = new PosOrder();
        refunded.setStatus(OrderStatus.REFUNDED);
        refunded.setPaymentMethod(PaymentMethod.CARD);

        when(orderRepository.findOrdersInRange(any(), any())).thenReturn(List.of(completed, refunded));

        DailySalesSummaryResponse summary = reportService.getDailySummary(LocalDate.of(2026, 12, 10));

        assertThat(summary.completedOrderCount()).isEqualTo(1);
        assertThat(summary.refundedOrderCount()).isEqualTo(1);
        assertThat(summary.netSales()).isEqualByComparingTo("7.35");
        assertThat(summary.averageOrderValue()).isEqualByComparingTo("7.35");
        assertThat(summary.topSellingProducts()).hasSize(1);
        assertThat(summary.topSellingProducts().get(0).quantitySold()).isEqualTo(2);
    }
}
