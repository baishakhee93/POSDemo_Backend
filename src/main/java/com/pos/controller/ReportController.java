package com.pos.controller;

import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.dto.ReportDtos.DailySalesSummaryResponse;
import com.pos.entity.*;
import com.pos.repository.*;
import com.pos.service.ProductService;
import com.pos.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports & Analytics", description = "Sales, inventory, purchase, P&L, tax/GST, expenses, and export reports")
public class ReportController {

    private final ReportService reportService;
    private final ProductService productService;
    private final PosOrderRepository orderRepository;
    private final StockMovementRepository movementRepository;
    private final PurchaseOrderRepository poRepository;
    private final ExpenseRepository expenseRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final ProductReturnRepository returnRepository;

    public ReportController(
            ReportService reportService,
            ProductService productService,
            PosOrderRepository orderRepository,
            StockMovementRepository movementRepository,
            PurchaseOrderRepository poRepository,
            ExpenseRepository expenseRepository,
            PaymentTransactionRepository paymentRepository,
            ProductReturnRepository returnRepository
    ) {
        this.reportService = reportService;
        this.productService = productService;
        this.orderRepository = orderRepository;
        this.movementRepository = movementRepository;
        this.poRepository = poRepository;
        this.expenseRepository = expenseRepository;
        this.paymentRepository = paymentRepository;
        this.returnRepository = returnRepository;
    }

    @GetMapping("/daily-summary")
    @Operation(summary = "Daily sales summary")
    public DailySalesSummaryResponse dailySummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        return reportService.getDailySummary(date);
    }

    @GetMapping("/low-stock")
    @Operation(summary = "Low stock products")
    public List<ProductResponse> lowStockProducts() {
        return productService.findLowStock();
    }

    @GetMapping("/daily-sales")
    @Operation(summary = "Daily sales report")
    public Map<String, Object> dailySales(
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return salesSummaryForPeriod(storeId, from != null ? from : LocalDate.now(ZoneOffset.UTC), to != null ? to : LocalDate.now(ZoneOffset.UTC));
    }

    @GetMapping("/weekly-sales")
    @Operation(summary = "Weekly sales report")
    public Map<String, Object> weeklySales(@RequestParam(required = false) Long storeId) {
        LocalDate end = LocalDate.now(ZoneOffset.UTC);
        return salesSummaryForPeriod(storeId, end.minusDays(6), end);
    }

    @GetMapping("/monthly-sales")
    @Operation(summary = "Monthly sales report")
    public Map<String, Object> monthlySales(@RequestParam(required = false) Long storeId) {
        LocalDate end = LocalDate.now(ZoneOffset.UTC);
        return salesSummaryForPeriod(storeId, end.withDayOfMonth(1), end);
    }

    @GetMapping("/annual-sales")
    @Operation(summary = "Annual sales report")
    public Map<String, Object> annualSales(@RequestParam(required = false) Long storeId) {
        LocalDate end = LocalDate.now(ZoneOffset.UTC);
        return salesSummaryForPeriod(storeId, end.withDayOfYear(1), end);
    }

    @GetMapping("/product-sales")
    @Operation(summary = "Product sales breakdown")
    public Object productSales(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return reportService.getDailySummary(date).topSellingProducts();
    }

    @GetMapping("/category-sales")
    @Transactional(readOnly = true)
    @Operation(summary = "Category sales breakdown")
    public List<Map<String, Object>> categorySales() {
        Map<String, BigDecimal> totals = new HashMap<>();
        for (PosOrder order : completedOrders(null, null, null)) {
            for (OrderItem item : order.getItems()) {
                String cat = item.getProduct().getCategory() != null ? item.getProduct().getCategory().getName() : "Uncategorized";
                totals.merge(cat, item.getLineTotal(), BigDecimal::add);
            }
        }
        return totals.entrySet().stream()
                .map(e -> Map.<String, Object>of("category", e.getKey(), "revenue", e.getValue()))
                .toList();
    }

    @GetMapping("/store-sales")
    @Operation(summary = "Store sales breakdown")
    public List<Map<String, Object>> storeSales() {
        Map<Long, BigDecimal> totals = new HashMap<>();
        for (PosOrder o : completedOrders(null, null, null)) {
            totals.merge(o.getStoreId() != null ? o.getStoreId() : 0L, o.getTotalAmount(), BigDecimal::add);
        }
        return totals.entrySet().stream()
                .map(e -> Map.<String, Object>of("storeId", e.getKey(), "revenue", e.getValue()))
                .toList();
    }

    @GetMapping("/cashier-sales")
    @Operation(summary = "Cashier sales breakdown")
    public List<Map<String, Object>> cashierSales() {
        Map<String, BigDecimal> totals = new HashMap<>();
        for (PosOrder o : completedOrders(null, null, null)) {
            totals.merge(o.getCashierName() != null ? o.getCashierName() : "Unknown", o.getTotalAmount(), BigDecimal::add);
        }
        return totals.entrySet().stream()
                .map(e -> Map.<String, Object>of("cashierName", e.getKey(), "revenue", e.getValue()))
                .toList();
    }

    @GetMapping("/inventory")
    @Operation(summary = "Inventory report")
    public Map<String, Object> inventoryReport() {
        List<ProductResponse> low = productService.findLowStock();
        return Map.of("lowStockCount", low.size(), "lowStockItems", low);
    }

    @GetMapping("/stock-movements")
    @Operation(summary = "Stock movements report")
    public List<StockMovement> stockMovements() {
        return movementRepository.findAll();
    }

    @GetMapping("/purchases")
    @Operation(summary = "Purchases report")
    public Map<String, Object> purchases() {
        List<PurchaseOrder> pos = poRepository.findAll();
        BigDecimal total = pos.stream().map(PurchaseOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("purchaseOrderCount", pos.size(), "totalPurchaseAmount", total);
    }

    @GetMapping("/profit-loss")
    @Operation(summary = "Profit and loss report")
    public Map<String, Object> profitLoss() {
        BigDecimal revenue = completedOrders(null, null, null).stream()
                .map(PosOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expenses = expenseRepository.findAll().stream()
                .map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("totalRevenue", revenue, "totalExpenses", expenses, "netProfit", revenue.subtract(expenses));
    }

    @GetMapping("/tax")
    @Operation(summary = "Tax report")
    public Map<String, Object> taxReport() {
        BigDecimal totalTax = completedOrders(null, null, null).stream()
                .map(PosOrder::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("totalTaxCollected", totalTax);
    }

    @GetMapping("/gst")
    @Operation(summary = "GST sales report (CGST/SGST/IGST)")
    public Map<String, Object> gstReport() {
        List<PosOrder> orders = completedOrders(null, null, null);
        BigDecimal cgst = orders.stream().map(PosOrder::getCgstAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal sgst = orders.stream().map(PosOrder::getSgstAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal igst = orders.stream().map(PosOrder::getIgstAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalTax = orders.stream().map(PosOrder::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("cgst", cgst, "sgst", sgst, "igst", igst, "totalTax", totalTax, "invoiceCount", orders.size());
    }

    @GetMapping("/expenses")
    @Operation(summary = "Expenses report")
    public Map<String, Object> expensesReport() {
        List<Expense> all = expenseRepository.findAll();
        BigDecimal total = all.stream().map(Expense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("expenseCount", all.size(), "totalExpenses", total);
    }

    @GetMapping("/payments")
    @Operation(summary = "Payments report")
    public Map<String, Object> paymentsReport() {
        List<PaymentTransaction> all = paymentRepository.findAll();
        Map<PaymentMethod, BigDecimal> byMethod = new EnumMap<>(PaymentMethod.class);
        for (PaymentTransaction tx : all) {
            if ("SUCCESS".equals(tx.getStatus())) {
                byMethod.merge(tx.getMethod(), tx.getAmount(), BigDecimal::add);
            }
        }
        return Map.of("transactionCount", all.size(), "byMethod", byMethod);
    }

    @GetMapping("/returns")
    @Operation(summary = "Returns report")
    public Map<String, Object> returnsReport() {
        List<ProductReturn> all = returnRepository.findAll();
        BigDecimal totalRefunded = all.stream().map(ProductReturn::getRefundAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of("returnCount", all.size(), "totalRefundAmount", totalRefunded);
    }

    @GetMapping("/export")
    @Operation(summary = "Export sales report CSV")
    public ResponseEntity<String> exportCsv() {
        StringBuilder sb = new StringBuilder("orderNumber,status,paymentMethod,subtotal,discount,tax,total,createdAt\n");
        for (PosOrder o : orderRepository.findAll()) {
            sb.append(o.getOrderNumber()).append(',')
                    .append(o.getStatus()).append(',')
                    .append(o.getPaymentMethod()).append(',')
                    .append(o.getSubtotal()).append(',')
                    .append(o.getDiscountAmount()).append(',')
                    .append(o.getTaxAmount()).append(',')
                    .append(o.getTotalAmount()).append(',')
                    .append(o.getCreatedAt()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=sales-report.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString());
    }

    private Map<String, Object> salesSummaryForPeriod(Long storeId, LocalDate from, LocalDate to) {
        List<PosOrder> orders = completedOrders(storeId, from, to);
        BigDecimal netSales = orders.stream().map(PosOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalTax = orders.stream().map(PosOrder::getTaxAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return Map.of(
                "storeId", storeId != null ? storeId : 0L,
                "from", from,
                "to", to,
                "orderCount", orders.size(),
                "netSales", netSales,
                "totalTax", totalTax
        );
    }

    private List<PosOrder> completedOrders(Long storeId, LocalDate from, LocalDate to) {
        Instant fromInst = from != null ? from.atStartOfDay().toInstant(ZoneOffset.UTC) : null;
        Instant toInst = to != null ? to.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC) : null;
        return orderRepository.findAll().stream()
                .filter(o -> o.getStatus() == OrderStatus.COMPLETED)
                .filter(o -> storeId == null || storeId.equals(o.getStoreId()))
                .filter(o -> fromInst == null || !o.getCreatedAt().isBefore(fromInst))
                .filter(o -> toInst == null || o.getCreatedAt().isBefore(toInst))
                .toList();
    }
}
