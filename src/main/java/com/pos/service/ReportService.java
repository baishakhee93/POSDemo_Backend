package com.pos.service;

import com.pos.dto.ReportDtos.DailySalesSummaryResponse;
import com.pos.dto.ReportDtos.TopSellingProduct;
import com.pos.entity.OrderItem;
import com.pos.entity.OrderStatus;
import com.pos.entity.PaymentMethod;
import com.pos.entity.PosOrder;
import com.pos.repository.PosOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ReportService {

    private final PosOrderRepository orderRepository;

    public ReportService(PosOrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public DailySalesSummaryResponse getDailySummary(LocalDate date) {
        LocalDate targetDate = date != null ? date : LocalDate.now(ZoneOffset.UTC);
        Instant from = targetDate.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = targetDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);

        List<PosOrder> orders = orderRepository.findOrdersInRange(from, to);

        long completedCount = 0;
        long refundedCount = 0;
        BigDecimal grossSales = BigDecimal.ZERO;
        BigDecimal totalDiscounts = BigDecimal.ZERO;
        BigDecimal totalTax = BigDecimal.ZERO;
        BigDecimal netSales = BigDecimal.ZERO;
        Map<PaymentMethod, BigDecimal> byPayment = new EnumMap<>(PaymentMethod.class);
        Map<Long, ProductAggregate> productStats = new HashMap<>();

        for (PosOrder order : orders) {
            if (order.getStatus() == OrderStatus.REFUNDED) {
                refundedCount++;
                continue;
            }
            if (order.getStatus() != OrderStatus.COMPLETED) {
                continue;
            }
            completedCount++;
            grossSales = grossSales.add(order.getSubtotal());
            totalDiscounts = totalDiscounts.add(order.getDiscountAmount());
            totalTax = totalTax.add(order.getTaxAmount());
            netSales = netSales.add(order.getTotalAmount());

            byPayment.merge(order.getPaymentMethod(), order.getTotalAmount(), BigDecimal::add);

            for (OrderItem item : order.getItems()) {
                Long productId = item.getProduct().getId();
                ProductAggregate agg = productStats.computeIfAbsent(
                        productId,
                        id -> new ProductAggregate(id, item.getProductName(), item.getProductSku())
                );
                agg.quantitySold += item.getQuantity();
                agg.revenue = agg.revenue.add(item.getLineTotal());
            }
        }

        BigDecimal averageOrderValue = completedCount > 0
                ? netSales.divide(BigDecimal.valueOf(completedCount), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        List<TopSellingProduct> topProducts = productStats.values().stream()
                .sorted(Comparator.comparingLong((ProductAggregate a) -> a.quantitySold).reversed())
                .limit(10)
                .map(a -> new TopSellingProduct(a.productId, a.name, a.sku, a.quantitySold, a.revenue))
                .toList();

        return new DailySalesSummaryResponse(
                targetDate,
                completedCount,
                refundedCount,
                grossSales,
                totalDiscounts,
                totalTax,
                netSales,
                averageOrderValue,
                byPayment,
                topProducts
        );
    }

    private static final class ProductAggregate {
        final Long productId;
        final String name;
        final String sku;
        long quantitySold = 0;
        BigDecimal revenue = BigDecimal.ZERO;

        ProductAggregate(Long productId, String name, String sku) {
            this.productId = productId;
            this.name = name;
            this.sku = sku;
        }
    }
}
