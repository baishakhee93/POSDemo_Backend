package com.pos.controller;

import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.*;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.PaymentTransactionRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.service.AuditLogService;
import com.pos.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/sales")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','CASHIER')")
@Tag(name = "Sales & Orders", description = "POS sales creation, completion, cancellation, void, and receipts")
public class SalesController {

    private final OrderService orderService;
    private final PosOrderRepository orderRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final AuditLogService auditLogService;

    public SalesController(
            OrderService orderService,
            PosOrderRepository orderRepository,
            PaymentTransactionRepository paymentRepository,
            AuditLogService auditLogService
    ) {
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.auditLogService = auditLogService;
    }

    @PostMapping
    @Operation(summary = "Create sale")
    public ResponseEntity<OrderResponse> createSale(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse res = orderService.createOrder(request);
        PaymentTransaction tx = new PaymentTransaction();
        tx.setOrderId(res.id());
        tx.setMethod(res.paymentMethod());
        tx.setAmount(res.totalAmount());
        tx.setStatus("SUCCESS");
        tx.setDetails("Recorded during sale creation");
        paymentRepository.save(tx);
        auditLogService.record("CREATE_SALE", "SALE", String.valueOf(res.id()), null, "Created sale " + res.orderNumber());
        return ResponseEntity.status(HttpStatus.CREATED).body(res);
    }

    @GetMapping
    @Operation(summary = "Sales history")
    public Page<OrderResponse> list(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return orderService.findOrders(status, from, to, pageable);
    }

    @GetMapping("/today")
    @Operation(summary = "Today's sales")
    public List<PosOrderSummary> todaySales() {
        Instant from = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = LocalDate.now(ZoneOffset.UTC).plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        return orderRepository.findOrdersInRange(from, to).stream().map(PosOrderSummary::from).toList();
    }

    @GetMapping("/search")
    @Operation(summary = "Search sales")
    public List<PosOrderSummary> search(@RequestParam String q) {
        return orderRepository.searchOrders(q.trim()).stream().map(PosOrderSummary::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Sale details")
    public OrderResponse getById(@PathVariable Long id) {
        return orderService.findById(id);
    }

    @PostMapping("/{id}/complete")
    @Transactional
    @Operation(summary = "Complete sale")
    public OrderResponse complete(@PathVariable Long id) {
        PosOrder order = findOrder(id);
        order.setStatus(OrderStatus.COMPLETED);
        orderRepository.save(order);
        return orderService.findById(id);
    }

    @PostMapping("/{id}/cancel")
    @Transactional
    @Operation(summary = "Cancel pending sale")
    public OrderResponse cancel(@PathVariable Long id) {
        PosOrder order = findOrder(id);
        if (order.getStatus() == OrderStatus.COMPLETED) {
            throw new ConflictException("Completed sale cannot be cancelled; use void or refund");
        }
        order.setStatus(OrderStatus.CANCELLED);
        orderRepository.save(order);
        return orderService.findById(id);
    }

    @PostMapping("/{id}/void")
    @Transactional
    @Operation(summary = "Authorized sale reversal (void)")
    public OrderResponse voidSale(@PathVariable Long id) {
        PosOrder order = findOrder(id);
        if (order.getStatus() == OrderStatus.VOIDED) {
            throw new ConflictException("Sale already voided");
        }
        for (OrderItem item : order.getItems()) {
            Product p = item.getProduct();
            p.setStockQuantity(p.getStockQuantity() + item.getQuantity());
        }
        order.setStatus(OrderStatus.VOIDED);
        orderRepository.save(order);
        auditLogService.record("VOID_SALE", "SALE", String.valueOf(id), order.getStoreId(), "Voided sale " + order.getOrderNumber());
        return orderService.findById(id);
    }

    @GetMapping("/{id}/items")
    @Operation(summary = "Purchased items for a sale")
    public Object items(@PathVariable Long id) {
        return orderService.findById(id).items();
    }

    @GetMapping("/{id}/payments")
    @Operation(summary = "Payment details for a sale")
    public List<PaymentTransaction> payments(@PathVariable Long id) {
        findOrder(id);
        return paymentRepository.findAllByOrderId(id);
    }

    @GetMapping("/{id}/receipt")
    @Operation(summary = "Receipt details for a sale")
    public Map<String, Object> receipt(@PathVariable Long id) {
        OrderResponse order = orderService.findById(id);
        return Map.ofEntries(
                Map.entry("receiptNumber", order.orderNumber()),
                Map.entry("issuedAt", order.createdAt()),
                Map.entry("cashier", order.cashierName() != null ? order.cashierName() : ""),
                Map.entry("status", order.status()),
                Map.entry("paymentMethod", order.paymentMethod()),
                Map.entry("subtotal", order.subtotal()),
                Map.entry("discountAmount", order.discountAmount()),
                Map.entry("taxAmount", order.taxAmount()),
                Map.entry("totalAmount", order.totalAmount()),
                Map.entry("amountTendered", order.amountTendered()),
                Map.entry("changeAmount", order.changeAmount()),
                Map.entry("items", order.items())
        );
    }

    private PosOrder findOrder(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + id));
    }

    public record PosOrderSummary(
            Long id, String orderNumber, OrderStatus status, PaymentMethod paymentMethod,
            java.math.BigDecimal totalAmount, String cashierName, Instant createdAt
    ) {
        static PosOrderSummary from(PosOrder o) {
            return new PosOrderSummary(o.getId(), o.getOrderNumber(), o.getStatus(), o.getPaymentMethod(),
                    o.getTotalAmount(), o.getCashierName(), o.getCreatedAt());
        }
    }
}
