package com.pos.controller;

import com.pos.entity.*;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.*;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/v1/purchase-orders")
@Tag(name = "Purchase Orders", description = "Supplier purchase orders and goods receipts")
public class PurchaseOrderController {

    private final PurchaseOrderRepository poRepository;
    private final SupplierRepository supplierRepository;
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final GoodsReceiptRepository goodsReceiptRepository;
    private final StockMovementRepository movementRepository;

    public record PoItemInput(@NotNull Long productId, @NotNull @Min(1) Integer quantity, @NotNull @DecimalMin("0.00") BigDecimal unitCost) {}
    public record PoRequest(@NotNull Long supplierId, Long storeId, String notes, @NotEmpty @Valid List<PoItemInput> items) {}
    public record ReceiveItemInput(@NotNull Long productId, @NotNull @Min(1) Integer receivedQuantity) {}
    public record ReceiveGoodsRequest(String notes, List<ReceiveItemInput> items) {}

    public PurchaseOrderController(
            PurchaseOrderRepository poRepository,
            SupplierRepository supplierRepository,
            ProductService productService,
            ProductRepository productRepository,
            GoodsReceiptRepository goodsReceiptRepository,
            StockMovementRepository movementRepository
    ) {
        this.poRepository = poRepository;
        this.supplierRepository = supplierRepository;
        this.productService = productService;
        this.productRepository = productRepository;
        this.goodsReceiptRepository = goodsReceiptRepository;
        this.movementRepository = movementRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Purchase order list")
    public List<Map<String, Object>> list() {
        return poRepository.findAll().stream().map(this::toDto).toList();
    }

    @PostMapping
    @Transactional
    @Operation(summary = "Create purchase order")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody PoRequest req) {
        Supplier supplier = supplierRepository.findById(req.supplierId())
                .orElseThrow(() -> new ResourceNotFoundException("Supplier not found: " + req.supplierId()));
        PurchaseOrder po = new PurchaseOrder();
        po.setPoNumber("PO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        po.setSupplier(supplier);
        po.setStoreId(req.storeId());
        po.setNotes(req.notes());
        populateItems(po, req.items());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(poRepository.save(po)));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Purchase order details")
    public Map<String, Object> getById(@PathVariable Long id) {
        return toDto(findPo(id));
    }

    @PutMapping("/{id}")
    @Transactional
    @Operation(summary = "Update purchase order")
    public Map<String, Object> update(@PathVariable Long id, @Valid @RequestBody PoRequest req) {
        PurchaseOrder po = findPo(id);
        if (!"DRAFT".equals(po.getStatus())) {
            throw new BadRequestException("Only DRAFT purchase orders can be updated");
        }
        po.setStoreId(req.storeId());
        po.setNotes(req.notes());
        po.getItems().clear();
        populateItems(po, req.items());
        return toDto(poRepository.save(po));
    }

    @PostMapping("/{id}/approve")
    @Transactional
    @Operation(summary = "Approve purchase order")
    public Map<String, Object> approve(@PathVariable Long id) {
        PurchaseOrder po = findPo(id);
        po.setStatus("APPROVED");
        return toDto(poRepository.save(po));
    }

    @PostMapping("/{id}/receive")
    @Transactional
    @Operation(summary = "Receive goods into inventory")
    public Map<String, Object> receive(@PathVariable Long id, @RequestBody(required = false) ReceiveGoodsRequest req) {
        PurchaseOrder po = findPo(id);
        if ("CANCELLED".equals(po.getStatus())) {
            throw new BadRequestException("Cannot receive cancelled purchase order");
        }

        Map<Long, Integer> requestedMap = new HashMap<>();
        if (req != null && req.items() != null) {
            for (ReceiveItemInput item : req.items()) {
                requestedMap.put(item.productId(), item.receivedQuantity());
            }
        }

        boolean allReceived = true;
        for (PurchaseOrderItem item : po.getItems()) {
            int remaining = item.getOrderedQuantity() - item.getReceivedQuantity();
            int qtyToReceive = requestedMap.isEmpty()
                    ? remaining
                    : Math.min(remaining, requestedMap.getOrDefault(item.getProduct().getId(), 0));

            if (qtyToReceive > 0) {
                item.setReceivedQuantity(item.getReceivedQuantity() + qtyToReceive);
                Product p = item.getProduct();
                p.setStockQuantity(p.getStockQuantity() + qtyToReceive);
                productRepository.save(p);

                StockMovement mv = new StockMovement();
                mv.setProduct(p);
                mv.setStoreId(po.getStoreId());
                mv.setMovementType("STOCK_IN");
                mv.setQuantityDelta(qtyToReceive);
                mv.setBalanceAfter(p.getStockQuantity());
                mv.setReferenceNumber(po.getPoNumber());
                mv.setReason("Purchase order goods receipt");
                movementRepository.save(mv);
            }
            if (item.getReceivedQuantity() < item.getOrderedQuantity()) {
                allReceived = false;
            }
        }

        po.setStatus(allReceived ? "RECEIVED" : "PARTIAL_RECEIVED");
        poRepository.save(po);

        GoodsReceipt gr = new GoodsReceipt();
        gr.setPurchaseOrder(po);
        gr.setReceiptNumber("GRN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        gr.setNotes(req != null ? req.notes() : null);
        goodsReceiptRepository.save(gr);

        return toDto(po);
    }

    @PostMapping("/{id}/cancel")
    @Transactional
    @Operation(summary = "Cancel purchase order")
    public Map<String, Object> cancel(@PathVariable Long id) {
        PurchaseOrder po = findPo(id);
        po.setStatus("CANCELLED");
        return toDto(poRepository.save(po));
    }

    @GetMapping("/{id}/receipts")
    @Operation(summary = "Goods receipt history")
    public List<Map<String, Object>> receipts(@PathVariable Long id) {
        findPo(id);
        return goodsReceiptRepository.findAllByPurchaseOrderIdOrderByReceivedAtDesc(id).stream()
                .map(r -> Map.<String, Object>of(
                        "id", r.getId(),
                        "receiptNumber", r.getReceiptNumber(),
                        "notes", r.getNotes() != null ? r.getNotes() : "",
                        "receivedAt", r.getReceivedAt()
                ))
                .toList();
    }

    private void populateItems(PurchaseOrder po, List<PoItemInput> inputs) {
        BigDecimal total = BigDecimal.ZERO;
        for (PoItemInput input : inputs) {
            Product p = productService.getProductEntity(input.productId());
            PurchaseOrderItem item = new PurchaseOrderItem();
            item.setPurchaseOrder(po);
            item.setProduct(p);
            item.setOrderedQuantity(input.quantity());
            item.setUnitCost(input.unitCost());
            po.getItems().add(item);
            total = total.add(input.unitCost().multiply(BigDecimal.valueOf(input.quantity())));
        }
        po.setTotalAmount(total);
    }

    private PurchaseOrder findPo(Long id) {
        return poRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Purchase order not found: " + id));
    }

    private Map<String, Object> toDto(PurchaseOrder po) {
        return Map.of(
                "id", po.getId(),
                "poNumber", po.getPoNumber(),
                "supplierId", po.getSupplier().getId(),
                "supplierName", po.getSupplier().getName(),
                "storeId", po.getStoreId() != null ? po.getStoreId() : 0L,
                "status", po.getStatus(),
                "totalAmount", po.getTotalAmount(),
                "itemCount", po.getItems().size(),
                "createdAt", po.getCreatedAt()
        );
    }
}
