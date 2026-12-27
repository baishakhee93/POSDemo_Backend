package com.pos.controller;

import com.pos.dto.OrderDtos.CreateOrderItemRequest;
import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.entity.*;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.*;
import com.pos.service.AuditLogService;
import com.pos.service.OrderService;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/pos")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','CASHIER')")
@Tag(name = "POS Register", description = "Register catalog, quoting, sales, cash tender, returns, and reports")
public class PosApiController {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final ProductRepository productRepository;
    private final ProductBarcodeRepository barcodeRepository;
    private final ProductService productService;
    private final OrderService orderService;
    private final PosOrderRepository orderRepository;
    private final PaymentTransactionRepository paymentRepository;
    private final ProductReturnRepository returnRepository;
    private final StockMovementRepository movementRepository;
    private final CashierShiftRepository shiftRepository;
    private final AuditLogService auditLogService;

    public record CashPaymentRequest(@NotNull @DecimalMin("0.01") BigDecimal amountReceived, String idempotencyKey) {
        public CashPaymentRequest(BigDecimal amountReceived) {
            this(amountReceived, null);
        }
    }
    public record PosReturnItem(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record PosReturnRequest(@NotEmpty @Valid List<PosReturnItem> items, String reason) {}

    public PosApiController(
            ProductRepository productRepository,
            ProductBarcodeRepository barcodeRepository,
            ProductService productService,
            OrderService orderService,
            PosOrderRepository orderRepository,
            PaymentTransactionRepository paymentRepository,
            ProductReturnRepository returnRepository,
            StockMovementRepository movementRepository,
            CashierShiftRepository shiftRepository,
            AuditLogService auditLogService
    ) {
        this.productRepository = productRepository;
        this.barcodeRepository = barcodeRepository;
        this.productService = productService;
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.returnRepository = returnRepository;
        this.movementRepository = movementRepository;
        this.shiftRepository = shiftRepository;
        this.auditLogService = auditLogService;
    }

    @GetMapping("/products")
    @Transactional(readOnly = true)
    @Operation(summary = "Find register product by barcode or text")
    public Object products(@RequestParam(required = false) String barcode, @RequestParam(required = false) String q) {
        if (barcode != null && !barcode.isBlank()) {
            Product product = barcodeRepository.findByBarcode(barcode.trim())
                    .map(ProductBarcode::getProduct)
                    .orElseGet(() -> productRepository.findByBarcode(barcode.trim()).orElse(null));
            if (product == null || !product.isActive() || !visibleAtCurrentStore(product)) {
                throw new ResourceNotFoundException("Product not found for barcode: " + barcode);
            }
            return productService.toResponse(product);
        }
        List<Product> products = productRepository.findAll().stream()
                .filter(Product::isActive)
                .filter(this::visibleAtCurrentStore)
                .filter(product -> q == null || q.isBlank()
                        || product.getName().toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT))
                        || product.getSku().toLowerCase(Locale.ROOT).contains(q.trim().toLowerCase(Locale.ROOT)))
                .toList();
        return products.stream().map(productService::toResponse).toList();
    }

    @PostMapping("/sales/quote")
    @Transactional(readOnly = true)
    @Operation(summary = "Quote POS sale totals without changing stock")
    public Map<String, Object> quote(@Valid @RequestBody CreateOrderRequest request) {
        Map<Long, Integer> requestedQuantities = new HashMap<>();
        request.items().forEach(item -> requestedQuantities.merge(item.productId(), item.quantity(), Integer::sum));
        for (Map.Entry<Long, Integer> entry : requestedQuantities.entrySet()) {
            Product product = productRepository.findById(entry.getKey())
                    .filter(Product::isActive)
                    .orElseThrow(() -> new ResourceNotFoundException("Active product not found: " + entry.getKey()));
            if (product.getStockQuantity() < entry.getValue()) {
                throw new ConflictException("Insufficient stock for " + product.getName());
            }
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        BigDecimal itemDiscounts = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        List<Map<String, Object>> lines = new ArrayList<>();
        for (CreateOrderItemRequest item : request.items()) {
            Product product = productRepository.findById(item.productId())
                    .filter(Product::isActive)
                    .orElseThrow(() -> new ResourceNotFoundException("Active product not found: " + item.productId()));
            if (!visibleAtCurrentStore(product)) {
                throw new BadRequestException("Product is not available at the current store");
            }
            if (product.getStockQuantity() < item.quantity()) {
                throw new ConflictException("Insufficient stock for " + product.getName());
            }
            BigDecimal gross = product.getPrice().multiply(BigDecimal.valueOf(item.quantity())).setScale(2, RoundingMode.HALF_UP);
            BigDecimal discount = item.discountAmount() == null ? BigDecimal.ZERO : item.discountAmount();
            if (discount.compareTo(gross) > 0) throw new BadRequestException("Item discount exceeds item total");
            BigDecimal lineTax = gross.subtract(discount).multiply(product.getTaxRatePercent()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            subtotal = subtotal.add(gross);
            itemDiscounts = itemDiscounts.add(discount);
            tax = tax.add(lineTax);
            lines.add(Map.of("productId", product.getId(), "name", product.getName(), "quantity", item.quantity(),
                    "unitPrice", product.getPrice(), "discountAmount", discount, "taxAmount", lineTax,
                    "lineTotal", gross.subtract(discount).add(lineTax)));
        }
        BigDecimal orderDiscount = request.orderDiscountAmount() == null ? BigDecimal.ZERO : request.orderDiscountAmount();
        BigDecimal preDiscount = subtotal.subtract(itemDiscounts).add(tax);
        if (orderDiscount.compareTo(preDiscount) > 0) throw new BadRequestException("Order discount exceeds sale total");
        BigDecimal total = preDiscount.subtract(orderDiscount).setScale(2, RoundingMode.HALF_UP);
        return Map.of("subtotal", subtotal, "itemDiscounts", itemDiscounts, "orderDiscount", orderDiscount,
                "taxAmount", tax, "totalAmount", total, "items", lines);
    }

    @PostMapping("/sales")
    @Transactional
    @Operation(summary = "Create POS sale")
    public ResponseEntity<OrderResponse> createSale(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse order = orderService.createOrder(request);
        if (order.paymentMethod() != PaymentMethod.CASH) {
            PaymentTransaction payment = new PaymentTransaction();
            payment.setOrderId(order.id());
            payment.setMethod(order.paymentMethod());
            payment.setAmount(order.totalAmount());
            payment.setStatus("SUCCESS");
            payment.setDetails("Recorded during POS sale creation");
            paymentRepository.save(payment);
        }
        auditLogService.record("CREATE_POS_SALE", "SALE", String.valueOf(order.id()), null, order.orderNumber());
        return ResponseEntity.status(HttpStatus.CREATED).body(order);
    }

    @GetMapping("/sales")
    @Operation(summary = "List POS sales")
    public Page<OrderResponse> sales(
            @RequestParam(required = false) OrderStatus status,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return orderService.findOrders(status, null, null, pageable);
    }

    @GetMapping("/sales/{id}")
    @Operation(summary = "Get POS sale details")
    public OrderResponse sale(@PathVariable Long id) {
        return orderService.findById(id);
    }

    @GetMapping("/sales/{id}/receipt")
    @Operation(summary = "Get POS receipt content")
    public Map<String, Object> receipt(@PathVariable Long id) {
        OrderResponse order = orderService.findById(id);
        return Map.of("receiptNumber", order.orderNumber(), "issuedAt", order.createdAt(),
                "status", order.status(), "paymentMethod", order.paymentMethod(),
                "subtotal", order.subtotal(), "taxAmount", order.taxAmount(),
                "totalAmount", order.totalAmount(), "amountTendered", order.amountTendered(),
                "changeAmount", order.changeAmount(), "items", order.items());
    }

    @PostMapping("/sales/{id}/cash-payments")
    @Transactional
    @Operation(summary = "Record cash received and calculate change")
    public Map<String, Object> cashPayment(
            @PathVariable Long id,
            @Valid @RequestBody CashPaymentRequest request
    ) {
        PosOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + id));
        String idempotencyKey = (request.idempotencyKey() != null && !request.idempotencyKey().isBlank())
                ? request.idempotencyKey().trim()
                : null;
        if (idempotencyKey != null) {
            Optional<PaymentTransaction> duplicate = paymentRepository.findByOrderIdAndProviderReference(id, idempotencyKey);
            if (duplicate.isPresent()) {
                PaymentTransaction existingTx = duplicate.get();
                return Map.of(
                        "saleId", id,
                        "paymentId", existingTx.getId(),
                        "idempotencyKey", idempotencyKey,
                        "deduplicated", true,
                        "amountDue", existingTx.getAmount(),
                        "amountReceived", order.getAmountTendered() != null ? order.getAmountTendered() : existingTx.getAmount(),
                        "change", order.getChangeAmount() != null ? order.getChangeAmount() : BigDecimal.ZERO
                );
            }
        }
        BigDecimal paid = paymentRepository.findAllByOrderId(id).stream()
                .filter(payment -> "SUCCESS".equals(payment.getStatus()))
                .map(PaymentTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal due = order.getTotalAmount().subtract(paid).max(BigDecimal.ZERO);
        if (request.amountReceived().compareTo(due) < 0) {
            throw new BadRequestException("Cash received is less than the outstanding amount");
        }
        BigDecimal change = request.amountReceived().subtract(due);
        PaymentTransaction payment = new PaymentTransaction();
        payment.setOrderId(id);
        payment.setMethod(PaymentMethod.CASH);
        payment.setAmount(due);
        payment.setStatus("SUCCESS");
        if (idempotencyKey != null) {
            payment.setProviderReference(idempotencyKey);
        }
        payment.setDetails("Cash received; change " + change);
        PaymentTransaction savedPayment = paymentRepository.save(payment);
        order.setPaymentMethod(PaymentMethod.CASH);
        order.setAmountTendered(request.amountReceived());
        order.setChangeAmount(change);
        orderRepository.save(order);
        return Map.of(
                "saleId", id,
                "paymentId", savedPayment.getId(),
                "deduplicated", false,
                "amountDue", due,
                "amountReceived", request.amountReceived(),
                "change", change
        );
    }

    @PostMapping("/sales/{id}/returns")
    @Transactional
    @Operation(summary = "Request POS return with original-sale quantity validation")
    public ResponseEntity<Map<String, Object>> requestReturn(
            @PathVariable Long id,
            @Valid @RequestBody PosReturnRequest request
    ) {
        PosOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sale not found: " + id));
        Map<Long, Integer> sold = new HashMap<>();
        order.getItems().forEach(item -> sold.put(item.getProduct().getId(), item.getQuantity()));
        Map<Long, Integer> alreadyReturned = new HashMap<>();
        returnRepository.findAll().stream().filter(existing -> Objects.equals(existing.getOrderId(), id))
                .filter(existing -> !"REJECTED".equals(existing.getStatus()))
                .flatMap(existing -> existing.getItems().stream())
                .forEach(item -> alreadyReturned.merge(item.getProductId(), item.getQuantity(), Integer::sum));
        Map<Long, Integer> requestQuantities = new HashMap<>();
        BigDecimal refundAmount = BigDecimal.ZERO;
        for (PosReturnItem item : request.items()) {
            requestQuantities.merge(item.productId(), item.quantity(), Integer::sum);
        }
        for (Map.Entry<Long, Integer> entry : requestQuantities.entrySet()) {
            Integer soldQuantity = sold.get(entry.getKey());
            if (soldQuantity == null) throw new BadRequestException("Product was not included in the original sale");
            if (entry.getValue() + alreadyReturned.getOrDefault(entry.getKey(), 0) > soldQuantity) {
                throw new ConflictException("Return quantity exceeds the quantity sold");
            }
            OrderItem original = order.getItems().stream()
                    .filter(orderItem -> orderItem.getProduct().getId().equals(entry.getKey()))
                    .findFirst().orElseThrow();
            refundAmount = refundAmount.add(original.getLineTotal()
                    .multiply(BigDecimal.valueOf(entry.getValue()))
                    .divide(BigDecimal.valueOf(original.getQuantity()), 2, RoundingMode.HALF_UP));
        }
        ProductReturn productReturn = new ProductReturn();
        productReturn.setOrderId(id);
        productReturn.setReturnNumber("RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        productReturn.setRefundAmount(refundAmount);
        productReturn.setReason(request.reason());
        for (Map.Entry<Long, Integer> entry : requestQuantities.entrySet()) {
            ReturnItem item = new ReturnItem();
            item.setProductReturn(productReturn);
            item.setProductId(entry.getKey());
            item.setQuantity(entry.getValue());
            productReturn.getItems().add(item);
        }
        ProductReturn saved = returnRepository.save(productReturn);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "id", saved.getId(), "saleId", id, "status", saved.getStatus(),
                "refundAmount", saved.getRefundAmount(), "reason", saved.getReason() == null ? "" : saved.getReason()
        ));
    }

    @GetMapping("/reports/sales")
    @Transactional(readOnly = true)
    @Operation(summary = "POS sales totals and payment breakdown")
    public Map<String, Object> salesReport() {
        List<PosOrder> completed = orderRepository.findAll().stream()
                .filter(order -> order.getStatus() == OrderStatus.COMPLETED).toList();
        Map<PaymentMethod, BigDecimal> paymentBreakdown = new EnumMap<>(PaymentMethod.class);
        completed.forEach(order -> paymentBreakdown.merge(order.getPaymentMethod(), order.getTotalAmount(), BigDecimal::add));
        return Map.of("saleCount", completed.size(), "salesTotal", completed.stream()
                .map(PosOrder::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add),
                "paymentBreakdown", paymentBreakdown);
    }

    @GetMapping("/reports/shifts")
    @Transactional(readOnly = true)
    @Operation(summary = "POS shift and cash reconciliation report")
    public List<Map<String, Object>> shiftsReport() {
        return shiftRepository.findAll().stream().map(shift -> Map.<String, Object>of(
                "shiftId", shift.getId(), "registerId", shift.getRegisterId(), "status", shift.getStatus(),
                "openingCash", shift.getOpeningCash(), "expectedCash", shift.getExpectedCash(),
                "closingCash", shift.getClosingCash() == null ? BigDecimal.ZERO : shift.getClosingCash(),
                "variance", shift.getClosingCash() == null ? BigDecimal.ZERO : shift.getClosingCash().subtract(shift.getExpectedCash())
        )).toList();
    }

    private boolean visibleAtCurrentStore(Product product) {
        UserAccount current = auditLogService.getCurrentUserOrNull();
        if (current == null) return false;
        if (product.getStoreId() == null) return true;
        return current.getStores().stream().anyMatch(store -> store.getId().equals(product.getStoreId()));
    }
}
