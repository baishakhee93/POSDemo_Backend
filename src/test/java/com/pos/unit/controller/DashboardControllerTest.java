package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.ReportDtos.DailySalesSummaryResponse;
import com.pos.entity.OrderStatus;
import com.pos.entity.PaymentMethod;
import com.pos.entity.PosOrder;
import com.pos.repository.PosOrderRepository;
import com.pos.repository.StoreRepository;
import com.pos.service.ProductService;
import com.pos.service.ReportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    @Mock private ReportService reportService;
    @Mock private ProductService productService;
    @Mock private PosOrderRepository orderRepository;
    @Mock private StoreRepository storeRepository;

    @InjectMocks
    private DashboardController controller;

    @Test
    void summaryAndStoreAndCashierPerformanceAggregateData() {
        DailySalesSummaryResponse daily = new DailySalesSummaryResponse(
                LocalDate.now(), 2, 0, new BigDecimal("100.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("50.00"),
                Map.of(PaymentMethod.CASH, new BigDecimal("100.00")), List.of()
        );
        when(reportService.getDailySummary(any())).thenReturn(daily);
        when(productService.findLowStock()).thenReturn(List.of());
        when(storeRepository.count()).thenReturn(2L);

        var summary = controller.summary();
        assertThat(summary).containsEntry("todayOrders", 2L);
        assertThat(summary).containsEntry("storeCount", 2L);

        PosOrder o = new PosOrder();
        o.setStoreId(1L);
        o.setCashierName("Jane");
        o.setStatus(OrderStatus.COMPLETED);
        o.setTotalAmount(new BigDecimal("50.00"));
        when(orderRepository.findAll()).thenReturn(List.of(o));

        assertThat(controller.storePerformance()).hasSize(1);
        assertThat(controller.cashiers()).hasSize(1);
    }
}
