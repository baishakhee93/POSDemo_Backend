package com.pos.dto;

import com.pos.entity.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class ReportDtos {

    private ReportDtos() {}

    public record TopSellingProduct(
            Long productId,
            String productName,
            String productSku,
            long quantitySold,
            BigDecimal revenue
    ) {}

    public record DailySalesSummaryResponse(
            LocalDate date,
            long completedOrderCount,
            long refundedOrderCount,
            BigDecimal grossSales,
            BigDecimal totalDiscounts,
            BigDecimal totalTax,
            BigDecimal netSales,
            BigDecimal averageOrderValue,
            Map<PaymentMethod, BigDecimal> salesByPaymentMethod,
            List<TopSellingProduct> topSellingProducts
    ) {}
}
