package com.pos.controller;

import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.PaymentMethod;
import com.pos.entity.SyncCheckpoint;
import com.pos.entity.SyncConflict;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.*;
import com.pos.service.OrderService;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/sync")
@Tag(name = "Offline Synchronization", description = "Bootstrap, incremental pull, offline transaction push, and conflict resolution")
public class SyncController {

    private final ProductRepository productRepository;
    private final ProductService productService;
    private final CategoryRepository categoryRepository;
    private final CustomerRepository customerRepository;
    private final TaxRateRepository taxRateRepository;
    private final DiscountRuleRepository discountRepository;
    private final PosOrderRepository orderRepository;
    private final SyncConflictRepository conflictRepository;
    private final SyncCheckpointRepository checkpointRepository;
    private final OrderService orderService;

    public record OfflineSalePayload(
            @NotBlank String clientOrderId,
            @Valid @NotNull CreateOrderRequest order
    ) {}

    public record SyncPushRequest(
            @NotNull Long deviceId,
            List<OfflineSalePayload> sales
    ) {}

    public record ResolveConflictRequest(@NotBlank String resolution) {}

    public SyncController(
            ProductRepository productRepository,
            ProductService productService,
            CategoryRepository categoryRepository,
            CustomerRepository customerRepository,
            TaxRateRepository taxRateRepository,
            DiscountRuleRepository discountRepository,
            PosOrderRepository orderRepository,
            SyncConflictRepository conflictRepository,
            SyncCheckpointRepository checkpointRepository,
            OrderService orderService
    ) {
        this.productRepository = productRepository;
        this.productService = productService;
        this.categoryRepository = categoryRepository;
        this.customerRepository = customerRepository;
        this.taxRateRepository = taxRateRepository;
        this.discountRepository = discountRepository;
        this.orderRepository = orderRepository;
        this.conflictRepository = conflictRepository;
        this.checkpointRepository = checkpointRepository;
        this.orderService = orderService;
    }

    @GetMapping("/bootstrap")
    @Transactional(readOnly = true)
    @Operation(summary = "Initial master data snapshot for offline SQLDelight database")
    public Map<String, Object> bootstrap() {
        String cursor = Instant.now().toString();
        return Map.of(
                "cursor", cursor,
                "categories", categoryRepository.findAll(),
                "products", productRepository.findAll().stream().map(productService::toResponse).toList(),
                "customers", customerRepository.findAll(),
                "taxRates", taxRateRepository.findAll(),
                "discounts", discountRepository.findAll()
        );
    }

    @PostMapping("/push")
    @Transactional
    @Operation(summary = "Upload offline transactions (idempotent via clientOrderId)")
    public Map<String, Object> push(@Valid @RequestBody SyncPushRequest req) {
        List<Map<String, Object>> acknowledged = new ArrayList<>();
        List<Map<String, Object>> conflicts = new ArrayList<>();

        if (req.sales() != null) {
            for (OfflineSalePayload item : req.sales()) {
                var existing = orderRepository.findByClientOrderId(item.clientOrderId());
                if (existing.isPresent()) {
                    acknowledged.add(Map.of(
                            "clientOrderId", item.clientOrderId(),
                            "orderNumber", existing.get().getOrderNumber(),
                            "status", "ALREADY_SYNCED"
                    ));
                    continue;
                }
                if (item.order().paymentMethod() != PaymentMethod.CASH && item.order().paymentMethod() != PaymentMethod.SPLIT) {
                    // Enforce rule: online payments must not be marked successful offline unless verified
                    SyncConflict conflict = new SyncConflict();
                    conflict.setDeviceId(req.deviceId());
                    conflict.setEntityType("SALE");
                    conflict.setClientRecordId(item.clientOrderId());
                    conflict.setReason("Online payment requires server verification");
                    conflictRepository.save(conflict);
                    conflicts.add(Map.of("clientOrderId", item.clientOrderId(), "conflictId", conflict.getId(), "reason", conflict.getReason()));
                    continue;
                }
                try {
                    OrderResponse created = orderService.createOrder(item.order());
                    orderRepository.findById(created.id()).ifPresent(o -> {
                        o.setClientOrderId(item.clientOrderId());
                        orderRepository.save(o);
                    });
                    acknowledged.add(Map.of(
                            "clientOrderId", item.clientOrderId(),
                            "orderId", created.id(),
                            "orderNumber", created.orderNumber(),
                            "status", "SYNCED"
                    ));
                } catch (Exception ex) {
                    SyncConflict conflict = new SyncConflict();
                    conflict.setDeviceId(req.deviceId());
                    conflict.setEntityType("SALE");
                    conflict.setClientRecordId(item.clientOrderId());
                    conflict.setReason(ex.getMessage());
                    conflictRepository.save(conflict);
                    conflicts.add(Map.of("clientOrderId", item.clientOrderId(), "conflictId", conflict.getId(), "reason", ex.getMessage()));
                }
            }
        }

        String cursor = Instant.now().toString();
        SyncCheckpoint cp = checkpointRepository.findByDeviceId(req.deviceId()).orElseGet(SyncCheckpoint::new);
        cp.setDeviceId(req.deviceId());
        cp.setCursorToken(cursor);
        cp.setLastSyncedAt(Instant.now());
        checkpointRepository.save(cp);

        return Map.of("acknowledged", acknowledged, "conflicts", conflicts, "cursor", cursor);
    }

    @GetMapping("/pull")
    @Transactional(readOnly = true)
    @Operation(summary = "Download incremental changes since cursor")
    public Map<String, Object> pull(@RequestParam(required = false) String since) {
        Instant sinceInstant = since != null && !since.isBlank() ? Instant.parse(since) : Instant.EPOCH;
        var updatedProducts = productRepository.findAll().stream()
                .filter(p -> p.getUpdatedAt().isAfter(sinceInstant))
                .map(productService::toResponse)
                .toList();
        return Map.of(
                "cursor", Instant.now().toString(),
                "updatedProducts", updatedProducts
        );
    }

    @GetMapping("/status")
    @Operation(summary = "Synchronization status")
    public Map<String, Object> status(@RequestParam(required = false) Long deviceId) {
        long unresolved = conflictRepository.findAllByStatusOrderByCreatedAtDesc("UNRESOLVED").size();
        Optional<SyncCheckpoint> cp = deviceId != null ? checkpointRepository.findByDeviceId(deviceId) : Optional.empty();
        return Map.of(
                "healthy", true,
                "unresolvedConflicts", unresolved,
                "lastCheckpoint", cp.map(SyncCheckpoint::getCursorToken).orElse("")
        );
    }

    @GetMapping("/conflicts")
    @Operation(summary = "Get unresolved sync conflicts")
    public List<SyncConflict> conflicts() {
        return conflictRepository.findAllByStatusOrderByCreatedAtDesc("UNRESOLVED");
    }

    @PostMapping("/conflicts/{id}/resolve")
    @Operation(summary = "Resolve sync conflict")
    public SyncConflict resolveConflict(@PathVariable Long id, @Valid @RequestBody ResolveConflictRequest req) {
        SyncConflict conflict = conflictRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sync conflict not found: " + id));
        conflict.setStatus("RESOLVED");
        conflict.setResolution(req.resolution());
        conflict.setResolvedAt(Instant.now());
        return conflictRepository.save(conflict);
    }

    @GetMapping("/checkpoint")
    @Operation(summary = "Last sync cursor for device")
    public Map<String, Object> checkpoint(@RequestParam Long deviceId) {
        SyncCheckpoint cp = checkpointRepository.findByDeviceId(deviceId)
                .orElseThrow(() -> new ResourceNotFoundException("No checkpoint found for device: " + deviceId));
        return Map.of("deviceId", cp.getDeviceId(), "cursor", cp.getCursorToken(), "lastSyncedAt", cp.getLastSyncedAt());
    }
}
