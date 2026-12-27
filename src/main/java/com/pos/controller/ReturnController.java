package com.pos.controller;

import com.pos.entity.Product;
import com.pos.entity.ProductReturn;
import com.pos.entity.ReturnItem;
import com.pos.entity.StockMovement;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.ProductRepository;
import com.pos.repository.ProductReturnRepository;
import com.pos.repository.StockMovementRepository;
import com.pos.service.ProductService;
import com.pos.service.MarketplaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('SUPER_ADMIN','CASHIER','CUSTOMER')")
@Tag(name = "Returns & Refunds", description = "Product returns, approvals, refunds, and restocking")
public class ReturnController {

    private final ProductReturnRepository returnRepository;
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final StockMovementRepository movementRepository;
    private final MarketplaceService marketplaceService;

    public record ReturnItemInput(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record CreateReturnRequest(
            @NotNull Long orderId,
            @NotNull @DecimalMin("0.00") BigDecimal refundAmount,
            String reason,
            @NotEmpty @Valid List<ReturnItemInput> items
    ) {}

    public ReturnController(
            ProductReturnRepository returnRepository,
            ProductService productService,
            ProductRepository productRepository,
            StockMovementRepository movementRepository,
            MarketplaceService marketplaceService
    ) {
        this.returnRepository = returnRepository;
        this.productService = productService;
        this.productRepository = productRepository;
        this.movementRepository = movementRepository;
        this.marketplaceService = marketplaceService;
    }

    @GetMapping("/returns")
    @Transactional(readOnly = true)
    @Operation(summary = "Return history")
    public List<Map<String, Object>> list() {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            return marketplaceService.customerReturns(false);
        }
        return returnRepository.findAll().stream().map(this::toDto).toList();
    }

    @PostMapping("/returns")
    @Transactional
    @Operation(summary = "Request product return")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody CreateReturnRequest req) {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            throw new com.pos.exception.BadRequestException("Use POST /orders/{id}/returns for marketplace returns");
        }
        ProductReturn pr = new ProductReturn();
        pr.setReturnNumber("RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        pr.setOrderId(req.orderId());
        pr.setRefundAmount(req.refundAmount());
        pr.setReason(req.reason());
        for (ReturnItemInput input : req.items()) {
            ReturnItem ri = new ReturnItem();
            ri.setProductReturn(pr);
            ri.setProductId(input.productId());
            ri.setQuantity(input.quantity());
            pr.getItems().add(ri);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(returnRepository.save(pr)));
    }

    @GetMapping("/returns/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Return details")
    public Map<String, Object> get(@PathVariable Long id) {
        ProductReturn productReturn = findReturn(id);
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()
                && !marketplaceService.ownsMarketplaceReturn(productReturn)) {
            throw new ResourceNotFoundException("Return not found: " + id);
        }
        return toDto(productReturn);
    }

    @PostMapping("/returns/{id}/approve")
    @Transactional
    @Operation(summary = "Approve return")
    public Map<String, Object> approve(@PathVariable Long id) {
        return transition(id, "APPROVED");
    }

    @PostMapping("/returns/{id}/reject")
    @Transactional
    @Operation(summary = "Reject return")
    public Map<String, Object> reject(@PathVariable Long id) {
        return transition(id, "REJECTED");
    }

    @PostMapping("/returns/{id}/refund")
    @Transactional
    @Operation(summary = "Process refund for return")
    public Map<String, Object> refund(@PathVariable Long id) {
        return transition(id, "REFUNDED");
    }

    @PostMapping("/returns/{id}/restock")
    @Transactional
    @Operation(summary = "Restock eligible returned items")
    public Map<String, Object> restock(@PathVariable Long id) {
        ProductReturn pr = findReturn(id);
        for (ReturnItem item : pr.getItems()) {
            Product p = productService.getProductEntity(item.getProductId());
            p.setStockQuantity(p.getStockQuantity() + item.getQuantity());
            productRepository.save(p);

            StockMovement mv = new StockMovement();
            mv.setProduct(p);
            mv.setMovementType("RETURN");
            mv.setQuantityDelta(item.getQuantity());
            mv.setBalanceAfter(p.getStockQuantity());
            mv.setReferenceNumber(pr.getReturnNumber());
            mv.setReason("Customer return restocked");
            movementRepository.save(mv);
        }
        pr.setStatus("RESTOCKED");
        return toDto(returnRepository.save(pr));
    }

    @GetMapping("/refunds")
    @Transactional(readOnly = true)
    @Operation(summary = "Refund history")
    public List<Map<String, Object>> refunds() {
        if (marketplaceService != null && marketplaceService.isCurrentCustomer()) {
            return marketplaceService.customerReturns(true);
        }
        return returnRepository.findAll().stream()
                .filter(r -> "REFUNDED".equals(r.getStatus()) || "RESTOCKED".equals(r.getStatus()))
                .map(this::toDto)
                .toList();
    }

    private Map<String, Object> transition(Long id, String status) {
        ProductReturn pr = findReturn(id);
        pr.setStatus(status);
        return toDto(returnRepository.save(pr));
    }

    private ProductReturn findReturn(Long id) {
        return returnRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Return not found: " + id));
    }

    private Map<String, Object> toDto(ProductReturn r) {
        return Map.of(
                "id", r.getId(),
                "returnNumber", r.getReturnNumber(),
                "orderId", r.getOrderId(),
                "status", r.getStatus(),
                "refundAmount", r.getRefundAmount(),
                "reason", r.getReason() != null ? r.getReason() : "",
                "itemCount", r.getItems().size(),
                "createdAt", r.getCreatedAt()
        );
    }
}
