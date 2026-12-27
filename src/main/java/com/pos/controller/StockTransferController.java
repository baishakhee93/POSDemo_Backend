package com.pos.controller;

import com.pos.entity.Product;
import com.pos.entity.StockTransfer;
import com.pos.entity.StockTransferItem;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.StockTransferRepository;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/stock-transfers")
@Tag(name = "Stock Transfers", description = "Inter-store stock transfer workflow")
public class StockTransferController {

    private final StockTransferRepository transferRepository;
    private final ProductService productService;

    public record TransferItemInput(@NotNull Long productId, @NotNull @Min(1) Integer quantity) {}
    public record TransferRequest(
            @NotNull Long fromStoreId,
            @NotNull Long toStoreId,
            String notes,
            @NotEmpty @Valid List<TransferItemInput> items
    ) {}

    public StockTransferController(StockTransferRepository transferRepository, ProductService productService) {
        this.transferRepository = transferRepository;
        this.productService = productService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Transfer list")
    public List<Map<String, Object>> list() {
        return transferRepository.findAll().stream().map(this::toDto).toList();
    }

    @PostMapping
    @Transactional
    @Operation(summary = "Create transfer")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody TransferRequest req) {
        if (req.fromStoreId().equals(req.toStoreId())) {
            throw new BadRequestException("Source and destination stores must be different");
        }
        StockTransfer st = new StockTransfer();
        st.setTransferNumber("TRF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        st.setFromStoreId(req.fromStoreId());
        st.setToStoreId(req.toStoreId());
        st.setNotes(req.notes());
        for (TransferItemInput input : req.items()) {
            Product p = productService.getProductEntity(input.productId());
            StockTransferItem item = new StockTransferItem();
            item.setStockTransfer(st);
            item.setProduct(p);
            item.setQuantity(input.quantity());
            st.getItems().add(item);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(transferRepository.save(st)));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Transfer details")
    public Map<String, Object> getById(@PathVariable Long id) {
        return toDto(findTransfer(id));
    }

    @PostMapping("/{id}/approve")
    @Transactional
    public Map<String, Object> approve(@PathVariable Long id) {
        return transition(id, "APPROVED");
    }

    @PostMapping("/{id}/dispatch")
    @Transactional
    public Map<String, Object> dispatch(@PathVariable Long id) {
        return transition(id, "DISPATCHED");
    }

    @PostMapping("/{id}/receive")
    @Transactional
    public Map<String, Object> receive(@PathVariable Long id) {
        return transition(id, "RECEIVED");
    }

    @PostMapping("/{id}/cancel")
    @Transactional
    public Map<String, Object> cancel(@PathVariable Long id) {
        return transition(id, "CANCELLED");
    }

    private Map<String, Object> transition(Long id, String status) {
        StockTransfer st = findTransfer(id);
        st.setStatus(status);
        return toDto(transferRepository.save(st));
    }

    private StockTransfer findTransfer(Long id) {
        return transferRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Stock transfer not found: " + id));
    }

    private Map<String, Object> toDto(StockTransfer st) {
        return Map.of(
                "id", st.getId(),
                "transferNumber", st.getTransferNumber(),
                "fromStoreId", st.getFromStoreId(),
                "toStoreId", st.getToStoreId(),
                "status", st.getStatus(),
                "itemCount", st.getItems().size(),
                "createdAt", st.getCreatedAt()
        );
    }
}
