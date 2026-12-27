package com.pos.controller;

import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.entity.Product;
import com.pos.entity.StockCount;
import com.pos.entity.StockCountItem;
import com.pos.entity.StockMovement;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.ProductRepository;
import com.pos.repository.StockCountRepository;
import com.pos.repository.StockMovementRepository;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/v1/inventory")
@Tag(name = "Inventory", description = "Stock levels, adjustments, movements, stock counts, and valuation")
public class InventoryController {

    private final ProductRepository productRepository;
    private final ProductService productService;
    private final StockMovementRepository movementRepository;
    private final StockCountRepository stockCountRepository;

    public record StockChangeRequest(
            @NotNull Long productId,
            Long storeId,
            @NotNull Integer quantity,
            String referenceNumber,
            String reason
    ) {}

    public record StockCountItemInput(@NotNull Long productId, @NotNull @Min(0) Integer countedQuantity) {}
    public record StartCountRequest(Long storeId, String notes, List<StockCountItemInput> items) {}

    public InventoryController(
            ProductRepository productRepository,
            ProductService productService,
            StockMovementRepository movementRepository,
            StockCountRepository stockCountRepository
    ) {
        this.productRepository = productRepository;
        this.productService = productService;
        this.movementRepository = movementRepository;
        this.stockCountRepository = stockCountRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Current stock")
    public List<ProductResponse> currentStock() {
        Long vendorStoreId = productService.resolveVendorStoreIdIfVendor().orElse(null);
        return productRepository.findAll().stream()
                .filter(p -> !p.isDeleted() && (vendorStoreId == null || vendorStoreId.equals(p.getStoreId())))
                .map(productService::toResponse)
                .toList();
    }

    @GetMapping("/low-stock")
    @Operation(summary = "Low stock products")
    public List<ProductResponse> lowStock() {
        return productService.findLowStock();
    }

    @GetMapping("/out-of-stock")
    @Transactional(readOnly = true)
    @Operation(summary = "Out-of-stock products")
    public List<ProductResponse> outOfStock() {
        return productRepository.findOutOfStockProducts().stream().map(productService::toResponse).toList();
    }

    @GetMapping("/expiring")
    @Transactional(readOnly = true)
    @Operation(summary = "Expiring products within N days (default 30)")
    public List<ProductResponse> expiring(@RequestParam(defaultValue = "30") int days) {
        LocalDate cutoff = LocalDate.now().plusDays(days);
        return productRepository.findExpiringProducts(cutoff).stream().map(productService::toResponse).toList();
    }

    @GetMapping("/products/{id}")
    @Operation(summary = "Product stock")
    public ProductResponse productStock(@PathVariable Long id) {
        return productService.findById(id);
    }

    @PostMapping("/adjustments")
    @Transactional
    @Operation(summary = "Stock adjustment (signed delta)")
    public ProductResponse adjust(@Valid @RequestBody StockChangeRequest req) {
        return applyMovement(req.productId(), req.storeId(), req.quantity(), "ADJUSTMENT", req.referenceNumber(), req.reason());
    }

    @PostMapping("/stock-in")
    @Transactional
    @Operation(summary = "Receive stock")
    public ProductResponse stockIn(@Valid @RequestBody StockChangeRequest req) {
        if (req.quantity() <= 0) throw new BadRequestException("Quantity must be positive");
        return applyMovement(req.productId(), req.storeId(), req.quantity(), "STOCK_IN", req.referenceNumber(), req.reason());
    }

    @PostMapping("/stock-out")
    @Transactional
    @Operation(summary = "Remove stock")
    public ProductResponse stockOut(@Valid @RequestBody StockChangeRequest req) {
        if (req.quantity() <= 0) throw new BadRequestException("Quantity must be positive");
        return applyMovement(req.productId(), req.storeId(), -req.quantity(), "STOCK_OUT", req.referenceNumber(), req.reason());
    }

    @GetMapping("/movements")
    @Transactional(readOnly = true)
    @Operation(summary = "Stock movement history")
    public Page<Map<String, Object>> movements(
            @RequestParam(required = false) Long productId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<StockMovement> page = productId != null
                ? movementRepository.findAllByProductIdOrderByCreatedAtDesc(productId, pageable)
                : movementRepository.findAll(pageable);
        return page.map(m -> Map.of(
                "id", m.getId(),
                "productId", m.getProduct().getId(),
                "productName", m.getProduct().getName(),
                "storeId", m.getStoreId() != null ? m.getStoreId() : 0L,
                "movementType", m.getMovementType(),
                "quantityDelta", m.getQuantityDelta(),
                "balanceAfter", m.getBalanceAfter(),
                "referenceNumber", m.getReferenceNumber() != null ? m.getReferenceNumber() : "",
                "reason", m.getReason() != null ? m.getReason() : "",
                "createdAt", m.getCreatedAt()
        ));
    }

    @PostMapping("/counts")
    @Transactional
    @Operation(summary = "Start physical stock count")
    public ResponseEntity<Map<String, Object>> startCount(@RequestBody StartCountRequest req) {
        StockCount count = new StockCount();
        count.setStoreId(req.storeId());
        count.setNotes(req.notes());
        if (req.items() != null) {
            for (StockCountItemInput input : req.items()) {
                Product p = productService.getProductEntity(input.productId());
                StockCountItem item = new StockCountItem();
                item.setStockCount(count);
                item.setProduct(p);
                item.setExpectedQuantity(p.getStockQuantity());
                item.setCountedQuantity(input.countedQuantity());
                count.getItems().add(item);
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(toCountDto(stockCountRepository.save(count)));
    }

    @PutMapping("/counts/{id}")
    @Transactional
    @Operation(summary = "Update stock count")
    public Map<String, Object> updateCount(@PathVariable Long id, @RequestBody StartCountRequest req) {
        StockCount count = findCount(id);
        if ("COMPLETED".equals(count.getStatus())) {
            throw new BadRequestException("Stock count already completed");
        }
        if (req.notes() != null) count.setNotes(req.notes());
        if (req.items() != null) {
            count.getItems().clear();
            for (StockCountItemInput input : req.items()) {
                Product p = productService.getProductEntity(input.productId());
                StockCountItem item = new StockCountItem();
                item.setStockCount(count);
                item.setProduct(p);
                item.setExpectedQuantity(p.getStockQuantity());
                item.setCountedQuantity(input.countedQuantity());
                count.getItems().add(item);
            }
        }
        return toCountDto(stockCountRepository.save(count));
    }

    @PostMapping("/counts/{id}/complete")
    @Transactional
    @Operation(summary = "Complete stock count and reconcile inventory")
    public Map<String, Object> completeCount(@PathVariable Long id) {
        StockCount count = findCount(id);
        if ("COMPLETED".equals(count.getStatus())) {
            throw new BadRequestException("Stock count already completed");
        }
        for (StockCountItem item : count.getItems()) {
            Product p = item.getProduct();
            int delta = item.getCountedQuantity() - p.getStockQuantity();
            if (delta != 0) {
                p.setStockQuantity(item.getCountedQuantity());
                productRepository.save(p);

                StockMovement mv = new StockMovement();
                mv.setProduct(p);
                mv.setStoreId(count.getStoreId());
                mv.setMovementType("COUNT");
                mv.setQuantityDelta(delta);
                mv.setBalanceAfter(p.getStockQuantity());
                mv.setReferenceNumber("COUNT-" + count.getId());
                mv.setReason("Physical stock count reconciliation");
                movementRepository.save(mv);
            }
        }
        count.setStatus("COMPLETED");
        count.setCompletedAt(Instant.now());
        return toCountDto(stockCountRepository.save(count));
    }

    @GetMapping("/valuation")
    @Operation(summary = "Stock valuation")
    public Map<String, Object> valuation() {
        Long vendorStoreId = productService.resolveVendorStoreIdIfVendor().orElse(null);
        List<Product> products = productRepository.findAll().stream()
                .filter(p -> !p.isDeleted() && (vendorStoreId == null || vendorStoreId.equals(p.getStoreId())))
                .toList();
        long totalUnits = 0;
        BigDecimal totalCostValue = BigDecimal.ZERO;
        BigDecimal totalRetailValue = BigDecimal.ZERO;
        for (Product p : products) {
            if (!p.isActive()) continue;
            int qty = p.getStockQuantity();
            totalUnits += qty;
            totalCostValue = totalCostValue.add(p.getCostPrice().multiply(BigDecimal.valueOf(qty)));
            totalRetailValue = totalRetailValue.add(p.getPrice().multiply(BigDecimal.valueOf(qty)));
        }
        return Map.of(
                "activeSkuCount", products.stream().filter(Product::isActive).count(),
                "totalUnits", totalUnits,
                "totalCostValue", totalCostValue,
                "totalRetailValue", totalRetailValue,
                "potentialGrossMargin", totalRetailValue.subtract(totalCostValue)
        );
    }

    private ProductResponse applyMovement(
            Long productId, Long storeId, int delta, String type, String ref, String reason
    ) {
        Product p = productService.getProductEntity(productId);
        int updated = p.getStockQuantity() + delta;
        if (updated < 0) {
            throw new BadRequestException("Insufficient stock for SKU " + p.getSku());
        }
        p.setStockQuantity(updated);
        productRepository.save(p);

        StockMovement mv = new StockMovement();
        mv.setProduct(p);
        mv.setStoreId(storeId);
        mv.setMovementType(type);
        mv.setQuantityDelta(delta);
        mv.setBalanceAfter(updated);
        mv.setReferenceNumber(ref);
        mv.setReason(reason);
        movementRepository.save(mv);
        return productService.toResponse(p);
    }

    private StockCount findCount(Long id) {
        return stockCountRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Stock count not found: " + id));
    }

    private Map<String, Object> toCountDto(StockCount c) {
        return Map.of(
                "id", c.getId(),
                "storeId", c.getStoreId() != null ? c.getStoreId() : 0L,
                "status", c.getStatus(),
                "notes", c.getNotes() != null ? c.getNotes() : "",
                "itemCount", c.getItems().size(),
                "startedAt", c.getStartedAt(),
                "completedAt", c.getCompletedAt() != null ? c.getCompletedAt() : ""
        );
    }
}
