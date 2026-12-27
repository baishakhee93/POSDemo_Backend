package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.pos.entity.OrderStatus;
import com.pos.entity.PosOrder;
import com.pos.entity.Store;
import com.pos.entity.UserAccount;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.OrganizationRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/stores")
@Tag(name = "Stores", description = "Manage retail stores, employees, and store summaries")
public class StoreController {

    private final StoreRepository storeRepository;
    private final OrganizationRepository organizationRepository;
    private final UserAccountRepository userRepository;
    private final PosOrderRepository orderRepository;

    public record StoreRequest(
            Long organizationId,
            @NotBlank String code,
            @NotBlank String name,
            String address,
            String stateCode,
            String gstin,
            String phone,
            String email,
            @JsonAlias({"category"}) String businessCategory,
            @JsonAlias({"storeValue", "estimatedValue"}) BigDecimal estimatedStoreValue,
            @JsonAlias({"image", "logoUrl", "storeImage", "storeImageUrl"}) String imageUrl
    ) {
        public StoreRequest(
                Long organizationId,
                String code,
                String name,
                String address,
                String stateCode,
                String gstin,
                String phone,
                String email
        ) {
            this(organizationId, code, name, address, stateCode, gstin, phone, email, null, null, null);
        }
    }

    public record StoreStatusRequest(@NotBlank String status) {}

    public StoreController(
            StoreRepository storeRepository,
            OrganizationRepository organizationRepository,
            UserAccountRepository userRepository,
            PosOrderRepository orderRepository
    ) {
        this.storeRepository = storeRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Get stores")
    public List<Map<String, Object>> list() {
        return storeRepository.findAll().stream().map(this::toDto).toList();
    }

    @PostMapping
    @Operation(summary = "Create store")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody StoreRequest req) {
        if (storeRepository.existsByCodeIgnoreCase(req.code().trim())) {
            throw new ConflictException("Store code already exists: " + req.code());
        }
        Store store = new Store();
        apply(store, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(storeRepository.save(store)));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Store details")
    public Map<String, Object> getById(@PathVariable Long id) {
        return toDto(findStore(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update store")
    public Map<String, Object> update(@PathVariable Long id, @Valid @RequestBody StoreRequest req) {
        Store store = findStore(id);
        apply(store, req);
        return toDto(storeRepository.save(store));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change store status")
    public Map<String, Object> changeStatus(@PathVariable Long id, @Valid @RequestBody StoreStatusRequest req) {
        Store store = findStore(id);
        store.setStatus(req.status().trim().toUpperCase());
        return toDto(storeRepository.save(store));
    }

    @GetMapping("/{id}/users")
    @Operation(summary = "Store employees")
    public List<Map<String, Object>> storeUsers(@PathVariable Long id) {
        findStore(id);
        return userRepository.findAllByStoresIdAndDeletedFalse(id).stream()
                .map(u -> Map.<String, Object>of(
                        "id", u.getId(),
                        "fullName", u.getFullName(),
                        "email", u.getEmail(),
                        "active", u.isActive()
                ))
                .toList();
    }

    @GetMapping("/{id}/summary")
    @Operation(summary = "Store summary")
    public Map<String, Object> storeSummary(@PathVariable Long id) {
        Store store = findStore(id);
        List<PosOrder> storeOrders = orderRepository.findAll().stream()
                .filter(o -> id.equals(o.getStoreId()) && o.getStatus() == OrderStatus.COMPLETED)
                .toList();
        BigDecimal revenue = storeOrders.stream()
                .map(PosOrder::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int employeeCount = userRepository.findAllByStoresIdAndDeletedFalse(id).size();
        return Map.of(
                "storeId", store.getId(),
                "storeCode", store.getCode(),
                "storeName", store.getName(),
                "status", store.getStatus(),
                "employeeCount", employeeCount,
                "completedOrderCount", storeOrders.size(),
                "totalRevenue", revenue
        );
    }

    private Store findStore(Long id) {
        return storeRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Store not found: " + id));
    }

    private void apply(Store store, StoreRequest req) {
        if (req.organizationId() != null) {
            store.setOrganization(organizationRepository.findById(req.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organization not found")));
        }
        store.setCode(req.code().trim().toUpperCase());
        store.setName(req.name().trim());
        store.setAddress(req.address());
        store.setStateCode(req.stateCode());
        store.setGstin(req.gstin());
        store.setPhone(req.phone());
        store.setEmail(req.email());
        if (req.businessCategory() != null) {
            store.setBusinessCategory(req.businessCategory().isBlank() ? null : req.businessCategory().trim());
        }
        if (req.estimatedStoreValue() != null) {
            store.setEstimatedStoreValue(req.estimatedStoreValue());
        }
        if (req.imageUrl() != null) {
            store.setImageUrl(req.imageUrl().isBlank() ? null : req.imageUrl().trim());
        }
    }

    private Map<String, Object> toDto(Store s) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", s.getId());
        dto.put("organizationId", s.getOrganization() != null ? s.getOrganization().getId() : 0L);
        dto.put("code", s.getCode());
        dto.put("name", s.getName());
        dto.put("address", s.getAddress() != null ? s.getAddress() : "");
        dto.put("stateCode", s.getStateCode() != null ? s.getStateCode() : "");
        dto.put("gstin", s.getGstin() != null ? s.getGstin() : "");
        dto.put("businessCategory", s.getBusinessCategory() != null ? s.getBusinessCategory() : "");
        dto.put("category", s.getBusinessCategory() != null ? s.getBusinessCategory() : "");
        dto.put("estimatedStoreValue", s.getEstimatedStoreValue() != null ? s.getEstimatedStoreValue() : BigDecimal.ZERO);
        dto.put("imageUrl", s.getImageUrl() != null ? s.getImageUrl() : "");
        dto.put("status", s.getStatus());
        dto.put("createdAt", s.getCreatedAt());
        return dto;
    }
}
