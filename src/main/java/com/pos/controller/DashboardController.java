package com.pos.controller;

import com.pos.dto.ReportDtos.DailySalesSummaryResponse;
import com.pos.entity.OrderStatus;
import com.pos.entity.PosOrder;
import com.pos.repository.PosOrderRepository;
import com.pos.repository.StoreRepository;
import com.pos.service.ProductService;
import com.pos.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/dashboard")
@Tag(name = "Dashboard", description = "POS dashboard KPIs, top products, stock alerts, and store/cashier performance")
public class DashboardController {

    private final ReportService reportService;
    private final ProductService productService;
    private final PosOrderRepository orderRepository;
    private final StoreRepository storeRepository;

    public DashboardController(
            ReportService reportService,
            ProductService productService,
            PosOrderRepository orderRepository,
            StoreRepository storeRepository
    ) {
        this.reportService = reportService;
        this.productService = productService;
        this.orderRepository = orderRepository;
        this.storeRepository = storeRepository;
    }

    @GetMapping("/summary")
    @Operation(summary = "Dashboard summary")
    public Map<String, Object> summary() {
        DailySalesSummaryResponse today = reportService.getDailySummary(LocalDate.now());
        return Map.of(
                "todaySales", today.netSales(),
                "todayOrders", today.completedOrderCount(),
                "averageOrderValue", today.averageOrderValue(),
                "lowStockCount", productService.findLowStock().size(),
                "storeCount", storeRepository.count()
        );
    }

    @GetMapping("/sales")
    @Operation(summary = "Sales overview")
    public DailySalesSummaryResponse sales() {
        return reportService.getDailySummary(LocalDate.now());
    }

    @GetMapping("/revenue")
    @Operation(summary = "Revenue overview")
    public Map<String, Object> revenue() {
        List<PosOrder> completed = orderRepository.findAll().stream()
                .filter(o -> o.getStatus() == OrderStatus.COMPLETED).toList();
        BigDecimal totalRevenue = completed.stream().map(PosOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalTax = completed.stream().map(PosOrder::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("totalRevenue", totalRevenue, "totalTax", totalTax, "completedOrders", completed.size());
    }

    @GetMapping("/top-products")
    @Operation(summary = "Best-selling products")
    public Object topProducts() {
        return reportService.getDailySummary(LocalDate.now()).topSellingProducts();
    }

    @GetMapping("/stock-alerts")
    @Operation(summary = "Inventory low-stock alerts")
    public Object stockAlerts() {
        return productService.findLowStock();
    }

    @GetMapping("/store-performance")
    @Operation(summary = "Store comparison")
    public List<Map<String, Object>> storePerformance() {
        Map<Long, BigDecimal> byStore = new HashMap<>();
        for (PosOrder o : orderRepository.findAll()) {
            if (o.getStatus() == OrderStatus.COMPLETED) {
                Long sid = o.getStoreId() != null ? o.getStoreId() : 0L;
                byStore.merge(sid, o.getTotalAmount(), BigDecimal::add);
            }
        }
        return byStore.entrySet().stream()
                .map(e -> Map.<String, Object>of("storeId", e.getKey(), "revenue", e.getValue()))
                .toList();
    }

    @GetMapping("/cashiers")
    @Operation(summary = "Cashier performance")
    public List<Map<String, Object>> cashiers() {
        Map<String, BigDecimal> byCashier = new HashMap<>();
        for (PosOrder o : orderRepository.findAll()) {
            if (o.getStatus() == OrderStatus.COMPLETED) {
                String cashier = o.getCashierName() != null ? o.getCashierName() : "Unknown";
                byCashier.merge(cashier, o.getTotalAmount(), BigDecimal::add);
            }
        }
        return byCashier.entrySet().stream()
                .map(e -> Map.<String, Object>of("cashierName", e.getKey(), "salesTotal", e.getValue()))
                .toList();
    }

    @GetMapping("/recent-transactions")
    @Operation(summary = "Recent transactions")
    public List<Map<String, Object>> recentTransactions() {
        return orderRepository.findAll().stream()
                .sorted(Comparator.comparing(PosOrder::getCreatedAt).reversed())
                .limit(20)
                .map(o -> Map.<String, Object>of(
                        "id", o.getId(),
                        "orderNumber", o.getOrderNumber(),
                        "status", o.getStatus(),
                        "paymentMethod", o.getPaymentMethod(),
                        "totalAmount", o.getTotalAmount(),
                        "createdAt", o.getCreatedAt()
                ))
                .toList();
    }
}
