package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.pos.dto.ProductDtos.ProductPatchRequest;
import com.pos.dto.ProductDtos.ProductRequest;
import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.entity.AuditLog;
import com.pos.entity.AppNotification;
import com.pos.entity.OrderStatus;
import com.pos.entity.MarketplaceOrder;
import com.pos.entity.PosOrder;
import com.pos.entity.Product;
import com.pos.entity.ProductReturn;
import com.pos.entity.Store;
import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.AuditLogRepository;
import com.pos.repository.AppNotificationRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.repository.MarketplaceOrderRepository;
import com.pos.repository.ProductRepository;
import com.pos.repository.ProductReturnRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import com.pos.repository.VendorPayoutRepository;
import com.pos.service.AccountDeletionService;
import com.pos.service.AccountPasswordService;
import com.pos.service.AuditLogService;
import com.pos.service.FileStorageService;
import com.pos.service.PayoutProvider;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Super Admin", description = "Account approvals, platform overview, and escalations")
public class AdminController {

    private final UserAccountRepository userRepository;
    private final StoreRepository storeRepository;
    private final PosOrderRepository orderRepository;
    private final MarketplaceOrderRepository marketplaceOrderRepository;
    private final ProductRepository productRepository;
    private final ProductReturnRepository returnRepository;
    private final AuditLogRepository auditLogRepository;
    private final AppNotificationRepository notificationRepository;
    private final VendorPayoutRepository payoutRepository;
    private final List<PayoutProvider> payoutProviders;
    private final AuditLogService auditLogService;
    private final AccountDeletionService accountDeletionService;
    private final PasswordEncoder passwordEncoder;
    private final AccountPasswordService accountPasswordService;
    private final FileStorageService fileStorageService;
    private final ProductService productService;

    public record AccountDecisionRequest(
            @JsonAlias({"decision", "action"}) @NotBlank String status,
            @JsonAlias({"note", "comment"}) String reason
    ) {}
    public record DisputeUpdateRequest(
            @NotBlank String status,
            @JsonAlias({"resolutionNote", "note"}) String resolution
    ) {}
    public record AdminPasswordRequest(@JsonAlias({"password", "new_password"}) @NotBlank String newPassword) {}
    public record AdminImageRequest(@JsonAlias({"image", "avatar", "avatarUrl", "profileImage", "logoUrl", "storeImage", "storeImageUrl"}) String imageUrl) {}

    public AdminController(
            UserAccountRepository userRepository,
            StoreRepository storeRepository,
            PosOrderRepository orderRepository,
            MarketplaceOrderRepository marketplaceOrderRepository,
            ProductRepository productRepository,
            ProductReturnRepository returnRepository,
            AuditLogRepository auditLogRepository,
            AppNotificationRepository notificationRepository,
            VendorPayoutRepository payoutRepository,
            List<PayoutProvider> payoutProviders,
            AuditLogService auditLogService,
            AccountDeletionService accountDeletionService,
            PasswordEncoder passwordEncoder,
            AccountPasswordService accountPasswordService,
            FileStorageService fileStorageService,
            ProductService productService
    ) {
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.orderRepository = orderRepository;
        this.marketplaceOrderRepository = marketplaceOrderRepository;
        this.productRepository = productRepository;
        this.returnRepository = returnRepository;
        this.auditLogRepository = auditLogRepository;
        this.notificationRepository = notificationRepository;
        this.payoutRepository = payoutRepository;
        this.payoutProviders = payoutProviders;
        this.auditLogService = auditLogService;
        this.accountDeletionService = accountDeletionService;
        this.passwordEncoder = passwordEncoder;
        this.accountPasswordService = accountPasswordService;
        this.fileStorageService = fileStorageService;
        this.productService = productService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Platform totals and recent activity")
    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        List<UserAccount> users = userRepository.findAllByDeletedFalse();
        List<PosOrder> orders = orderRepository.findAll();
        List<AuditLog> activity = auditLogRepository.findAll();
        long vendors = users.stream().filter(u -> hasRole(u, "VENDOR")).count();
        long customers = users.stream().filter(u -> hasRole(u, "CUSTOMER")).count();
        long pending = users.stream().filter(u -> "PENDING".equals(u.getAccountStatus())).count();
        return Map.of(
                "vendorTotal", vendors,
                "userTotal", customers,
                "pendingApprovals", pending,
                "salesTotal", orders.stream().filter(o -> o.getStatus() == OrderStatus.COMPLETED)
                        .map(PosOrder::getTotalAmount).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)
                        .add(marketplaceOrderRepository.findAllByOrderByCreatedAtDesc().stream()
                                .filter(o -> "DELIVERED".equals(o.getStatus()))
                                .map(MarketplaceOrder::getTotalAmount)
                                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add)),
                "recentActivity", activity.stream().sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                        .limit(10).toList()
        );
    }

    @GetMapping("/vendors")
    @Transactional(readOnly = true)
    @Operation(summary = "List vendor accounts")
    public List<Map<String, Object>> vendors(@RequestParam(required = false) String status) {
        return userRepository.findAllByDeletedFalse().stream()
                .filter(u -> hasRole(u, "VENDOR"))
                .filter(u -> status == null || status.equalsIgnoreCase(u.getAccountStatus()))
                .sorted(pendingAndNewestComparator())
                .map(this::vendorDto)
                .toList();
    }

    @GetMapping("/vendors/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Review vendor account and store")
    public Map<String, Object> vendor(@PathVariable Long id) {
        UserAccount user = findAccount(id, "VENDOR");
        Map<String, Object> result = vendorDto(user);
        result.put("activity", auditLogRepository.findAllByUserId(
                id, org.springframework.data.domain.Pageable.unpaged()).getContent());
        return result;
    }

    @PostMapping("/vendors/{id}/decisions")
    @Operation(summary = "Approve, reject, suspend, or restore a vendor")
    @Transactional
    public Map<String, Object> decideVendor(@PathVariable Long id, @Valid @RequestBody AccountDecisionRequest request) {
        UserAccount user = findAccount(id, "VENDOR");
        applyDecision(user, request);
        user.getStores().forEach(store -> store.setStatus("APPROVED".equals(user.getAccountStatus()) ? "ACTIVE" : user.getAccountStatus()));
        storeRepository.saveAll(user.getStores());
        return vendorDto(userRepository.save(user));
    }

    @RequestMapping(value = {"/vendors/{id}/password", "/vendors/{id}/change-password", "/vendors/{id}/reset-password"},
            method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Super Admin changes a vendor password")
    public Map<String, Object> changeVendorPassword(@PathVariable Long id, @Valid @RequestBody AdminPasswordRequest request) {
        UserAccount user = findAccount(id, "VENDOR");
        UserAccount saved = applyAdminPasswordChange(user, request.newPassword(), "ADMIN_VENDOR_PASSWORD_CHANGED");
        Map<String, Object> result = vendorDto(saved);
        result.put("message", "Vendor password updated successfully");
        return result;
    }

    @PostMapping(value = "/vendors/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Super Admin uploads a vendor image")
    public Map<String, Object> uploadVendorImage(
            @PathVariable Long id,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        UserAccount user = findAccount(id, "VENDOR");
        String url = fileStorageService.storeImage(file, image, user);
        return applyVendorImageUrl(user, url);
    }

    @RequestMapping(value = "/vendors/{id}/image", method = {RequestMethod.PUT, RequestMethod.PATCH}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Super Admin updates a vendor image URL")
    public Map<String, Object> updateVendorImageUrl(@PathVariable Long id, @RequestBody AdminImageRequest request) {
        UserAccount user = findAccount(id, "VENDOR");
        return applyVendorImageUrl(user, fileStorageService.normalizeImageUrl(request.imageUrl()));
    }

    @GetMapping("/vendors/{id}/products")
    @Transactional(readOnly = true)
    @Operation(summary = "List products belonging to a vendor")
    public List<ProductResponse> vendorProducts(@PathVariable Long id) {
        Long storeId = resolvePrimaryStoreId(findAccount(id, "VENDOR"));
        return productService.listForStore(storeId);
    }

    @PostMapping(value = "/vendors/{id}/products", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    @Operation(summary = "Super Admin adds a product for a specific vendor")
    public ProductResponse createVendorProduct(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        Long storeId = resolvePrimaryStoreId(findAccount(id, "VENDOR"));
        return productService.createForStore(storeId, request);
    }

    @PostMapping(value = "/vendors/{id}/products", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    @Operation(summary = "Super Admin adds a vendor product with optional image file or image URL")
    public ProductResponse createVendorProductMultipart(
            @PathVariable Long id,
            @RequestParam String name,
            @RequestParam String sku,
            @RequestParam(required = false) String barcode,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long brandId,
            @RequestParam BigDecimal price,
            @RequestParam(required = false) BigDecimal costPrice,
            @RequestParam(required = false) BigDecimal taxRatePercent,
            @RequestParam Integer stockQuantity,
            @RequestParam(required = false) Integer lowStockThreshold,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String imageUrl,
            @RequestParam(required = false) String imageLink,
            @RequestParam(required = false) String imageUrls,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        UserAccount vendor = findAccount(id, "VENDOR");
        Long storeId = resolvePrimaryStoreId(vendor);
        String resolvedImage = null;
        if ((file != null && !file.isEmpty()) || (image != null && !image.isEmpty())) {
            resolvedImage = fileStorageService.storeImage(file, image, auditLogService.getCurrentUserOrNull());
        } else {
            for (String candidate : new String[]{imageUrl, imageLink, imageUrls}) {
                if (candidate != null && !candidate.isBlank()) {
                    resolvedImage = candidate.trim();
                    break;
                }
            }
        }
        ProductRequest req = new ProductRequest(
                name, sku, barcode, description, categoryId, price, costPrice, taxRatePercent,
                stockQuantity, lowStockThreshold, active, resolvedImage, brandId, null, null, storeId, id
        );
        return productService.createForStore(storeId, req);
    }

    @RequestMapping(value = "/vendors/{id}/products/{productId}", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Super Admin edits a vendor product")
    public ProductResponse updateVendorProduct(
            @PathVariable Long id,
            @PathVariable Long productId,
            @Valid @RequestBody ProductPatchRequest request
    ) {
        Long storeId = resolvePrimaryStoreId(findAccount(id, "VENDOR"));
        return productService.patchForStore(storeId, productId, request);
    }

    @DeleteMapping("/vendors/{id}/products/{productId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    @Operation(summary = "Super Admin soft-deletes a vendor product")
    public void deleteVendorProduct(@PathVariable Long id, @PathVariable Long productId) {
        Long storeId = resolvePrimaryStoreId(findAccount(id, "VENDOR"));
        productService.deleteForStore(storeId, productId);
    }

    @DeleteMapping("/vendors/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    @Operation(summary = "Soft delete vendor account, suspend store, and deactivate vendor products")
    public void deleteVendor(@PathVariable Long id) {
        UserAccount vendor = findAccount(id, "VENDOR");
        accountDeletionService.softDeleteAccount(vendor, "Deleted by Super Admin");
        auditLogService.record("ADMIN_VENDOR_DELETED", "USER", String.valueOf(id), null, vendor.getEmail());
    }

    @GetMapping("/users")
    @Transactional(readOnly = true)
    @Operation(summary = "List customer accounts")
    public List<Map<String, Object>> users(@RequestParam(required = false) String status) {
        return userRepository.findAllByDeletedFalse().stream()
                .filter(u -> hasRole(u, "CUSTOMER")
                        || ("PENDING".equalsIgnoreCase(u.getAccountStatus()) && !hasRole(u, "VENDOR") && !hasRole(u, "SUPER_ADMIN")))
                .filter(u -> status == null || status.equalsIgnoreCase(u.getAccountStatus()))
                .sorted(pendingAndNewestComparator())
                .map(this::accountDto)
                .toList();
    }

    private Comparator<UserAccount> pendingAndNewestComparator() {
        return Comparator
                .comparingInt((UserAccount u) -> "PENDING".equalsIgnoreCase(u.getAccountStatus()) ? 0 : 1)
                .thenComparing(UserAccount::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
    }

    @GetMapping("/users/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Review customer account")
    public Map<String, Object> user(@PathVariable Long id) {
        UserAccount user = findCustomerOrStandardUser(id);
        Map<String, Object> result = accountDto(user);
        result.put("password", accountPasswordService.revealPassword(user));
        result.put("orders", marketplaceOrderRepository.findAllByUserIdOrderByCreatedAtDesc(id).stream()
                .map(this::marketplaceOrderDto).toList());
        result.put("activity", auditLogRepository.findAllByUserId(
                id, org.springframework.data.domain.Pageable.unpaged()).getContent());
        return result;
    }

    @PostMapping("/users/{id}/decisions")
    @Transactional
    @Operation(summary = "Approve, reject, suspend, or restore a customer")
    public Map<String, Object> decideUser(@PathVariable Long id, @Valid @RequestBody AccountDecisionRequest request) {
        UserAccount user = findCustomerOrStandardUser(id);
        applyDecision(user, request);
        return accountDto(userRepository.save(user));
    }

    @RequestMapping(value = {"/users/{id}/password", "/users/{id}/change-password", "/users/{id}/reset-password"},
            method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Super Admin changes a customer/user password")
    public Map<String, Object> changeUserPassword(@PathVariable Long id, @Valid @RequestBody AdminPasswordRequest request) {
        UserAccount user = userRepository.findById(id).filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
        UserAccount saved = applyAdminPasswordChange(user, request.newPassword(), "ADMIN_USER_PASSWORD_CHANGED");
        Map<String, Object> result = accountDto(saved);
        result.put("message", "User password updated successfully");
        return result;
    }

    @PostMapping(value = "/users/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Super Admin uploads a user profile image")
    public Map<String, Object> uploadUserImage(
            @PathVariable Long id,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        UserAccount user = userRepository.findById(id).filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
        user.setImageUrl(fileStorageService.storeImage(file, image, user));
        return accountDto(userRepository.save(user));
    }

    @RequestMapping(value = "/users/{id}/image", method = {RequestMethod.PUT, RequestMethod.PATCH}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Super Admin updates a user profile image URL")
    public Map<String, Object> updateUserImageUrl(@PathVariable Long id, @RequestBody AdminImageRequest request) {
        UserAccount user = userRepository.findById(id).filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
        user.setImageUrl(fileStorageService.normalizeImageUrl(request.imageUrl()));
        return accountDto(userRepository.save(user));
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    @Operation(summary = "Soft delete customer account")
    public void deleteUser(@PathVariable Long id) {
        UserAccount user = findCustomerOrStandardUser(id);
        accountDeletionService.softDeleteAccount(user, "Deleted by Super Admin");
        auditLogService.record("ADMIN_USER_DELETED", "USER", String.valueOf(id), null, user.getEmail());
    }

    private UserAccount findCustomerOrStandardUser(Long id) {
        UserAccount user = userRepository.findById(id).filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
        if (hasRole(user, "CUSTOMER")
                || (!hasRole(user, "VENDOR") && !hasRole(user, "SUPER_ADMIN"))) {
            return user;
        }
        throw new ResourceNotFoundException("CUSTOMER account not found: " + id);
    }

    @GetMapping("/deletion-requests")
    @Operation(summary = "List user and vendor account deletion requests")
    public List<Map<String, Object>> deletionRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String accountType
    ) {
        return accountDeletionService.listRequests(status, accountType);
    }

    @GetMapping("/deletion-requests/{id}")
    @Operation(summary = "Get details of an account deletion request")
    public Map<String, Object> deletionRequest(@PathVariable Long id) {
        return accountDeletionService.getRequest(id);
    }

    @PostMapping("/deletion-requests/{id}/decisions")
    @Operation(summary = "Approve or reject an account deletion request")
    public Map<String, Object> decideDeletionRequest(
            @PathVariable Long id,
            @Valid @RequestBody AccountDecisionRequest request
    ) {
        return accountDeletionService.decide(id, request.status(), request.reason());
    }

    @GetMapping("/activity")
    @Operation(summary = "Filter platform activity")
    public List<AuditLog> activity(
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) String event,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to
    ) {
        return auditLogRepository.findAll().stream()
                .filter(log -> accountId == null || accountId.equals(log.getUserId()))
                .filter(log -> event == null || event.equalsIgnoreCase(log.getAction()))
                .filter(log -> from == null || !log.getCreatedAt().isBefore(from))
                .filter(log -> to == null || log.getCreatedAt().isBefore(to))
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .toList();
    }

    @GetMapping("/orders")
    @Transactional(readOnly = true)
    @Operation(summary = "Monitor platform orders")
    public Map<String, Object> orders(
            @RequestParam(required = false) String status,
            @PageableDefault(size = 25, sort = "createdAt", direction = org.springframework.data.domain.Sort.Direction.DESC) Pageable pageable
    ) {
        java.util.Optional<OrderStatus> posStatus = status == null
                ? java.util.Optional.empty()
                : java.util.Arrays.stream(OrderStatus.values())
                        .filter(value -> value.name().equalsIgnoreCase(status.trim()))
                        .findFirst();
        Page<Map<String, Object>> posOrders = (status == null
                ? orderRepository.findFiltered(null, null, null, pageable)
                : posStatus.map(value -> orderRepository.findFiltered(value, null, null, pageable))
                        .orElseGet(() -> Page.empty(pageable)))
                .map(this::posOrderDto);
        List<Map<String, Object>> marketplaceOrders = marketplaceOrderRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(order -> status == null || status.equalsIgnoreCase(order.getStatus()))
                .map(this::marketplaceOrderDto)
                .toList();
        return Map.of("posOrders", posOrders, "marketplaceOrders", marketplaceOrders);
    }

    @GetMapping("/disputes")
    @Transactional(readOnly = true)
    @Operation(summary = "List returns and escalated cases")
    public List<Map<String, Object>> disputes(@RequestParam(required = false) String status) {
        return returnRepository.findAll().stream()
                .filter(r -> status == null || status.equalsIgnoreCase(r.getStatus()))
                .filter(r -> status != null || Set.of("DISPUTED", "PENDING", "REQUESTED").contains(r.getStatus()))
                .map(this::disputeDto)
                .toList();
    }

    @PatchMapping("/disputes/{id}")
    @Transactional
    @Operation(summary = "Resolve an escalated return or dispute")
    public Map<String, Object> updateDispute(@PathVariable Long id, @Valid @RequestBody DisputeUpdateRequest request) {
        Set<String> allowed = Set.of("RESOLVED", "REJECTED", "REFUNDED", "DISPUTED");
        String newStatus = request.status().trim().toUpperCase();
        if (!allowed.contains(newStatus)) {
            throw new BadRequestException("Unsupported dispute status: " + request.status());
        }
        ProductReturn item = returnRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Dispute not found: " + id));
        item.setStatus(newStatus);
        if (request.resolution() != null && !request.resolution().isBlank()) {
            item.setReason(request.resolution().trim());
        }
        ProductReturn saved = returnRepository.save(item);
        auditLogService.record("DISPUTE_" + newStatus, "RETURN", String.valueOf(id), null, request.resolution());
        return disputeDto(saved);
    }

    @GetMapping("/payouts")
    @Transactional(readOnly = true)
    @Operation(summary = "List vendor payouts with optional status or storeId filter")
    public List<Map<String, Object>> listPayouts(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long storeId
    ) {
        List<com.pos.entity.VendorPayout> payouts;
        if (storeId != null && status != null && !status.isBlank()) {
            payouts = payoutRepository.findAllByStoreIdAndStatusIgnoreCaseOrderByCreatedAtDesc(storeId, status.trim());
        } else if (storeId != null) {
            payouts = payoutRepository.findAllByStoreIdOrderByCreatedAtDesc(storeId);
        } else if (status != null && !status.isBlank()) {
            payouts = payoutRepository.findAllByStatusIgnoreCaseOrderByCreatedAtDesc(status.trim());
        } else {
            payouts = payoutRepository.findAllByOrderByCreatedAtDesc();
        }
        return payouts.stream().map(this::payoutDto).toList();
    }

    @GetMapping("/payouts/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Get vendor payout details")
    public Map<String, Object> payout(@PathVariable Long id) {
        com.pos.entity.VendorPayout payout = payoutRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found: " + id));
        return payoutDto(payout);
    }

    private Map<String, Object> payoutDto(com.pos.entity.VendorPayout payout) {
        return Map.of(
                "id", payout.getId(),
                "storeId", payout.getStoreId(),
                "fulfillmentId", payout.getFulfillment().getId(),
                "amount", payout.getAmount(),
                "status", payout.getStatus(),
                "providerReference", payout.getProviderReference() == null ? "" : payout.getProviderReference(),
                "createdAt", payout.getCreatedAt()
        );
    }

    @PostMapping("/payouts/{id}/transfer")
    @Transactional
    @Operation(summary = "Transfer a pending vendor payout through a configured provider")
    public Map<String, Object> transferPayout(@PathVariable Long id) {
        com.pos.entity.VendorPayout payout = payoutRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payout not found: " + id));
        if (!"PENDING".equals(payout.getStatus())) {
            throw new ConflictException("Only pending payouts can be transferred");
        }
        PayoutProvider provider = payoutProviders.stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_IMPLEMENTED, "No payout provider is configured"));
        String reference = provider.transfer(payout.getStoreId(), payout.getAmount(), "vendor-payout-" + id);
        payout.setProviderReference(reference);
        payout.setStatus("PAID");
        payoutRepository.save(payout);
        auditLogService.record("PAYOUT_PAID", "PAYOUT", String.valueOf(id), payout.getStoreId(), reference);
        return Map.of("id", id, "status", payout.getStatus(), "providerReference", reference);
    }

    private void applyDecision(UserAccount user, AccountDecisionRequest request) {
        String raw = request.status() == null ? "" : request.status().trim().toUpperCase(java.util.Locale.ROOT);
        String status = switch (raw) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            case "SUSPEND" -> "SUSPENDED";
            default -> raw;
        };
        if (!Set.of("APPROVED", "REJECTED", "SUSPENDED", "PENDING").contains(status)) {
            throw new BadRequestException("Unsupported account status: " + request.status());
        }
        user.setAccountStatus(status);
        user.setActive(!"SUSPENDED".equals(status) && !"REJECTED".equals(status));
        user.setApprovalReason(request.reason());
        UserAccount reviewer = auditLogService.getCurrentUserOrNull();
        user.setReviewedBy(reviewer != null ? reviewer.getEmail() : "system");
        user.setReviewedAt(Instant.now());
        auditLogService.record("ACCOUNT_" + status, "USER", String.valueOf(user.getId()), null, request.reason());
        AppNotification notification = new AppNotification();
        notification.setUserId(user.getId());
        notification.setTitle("Account " + status.toLowerCase(java.util.Locale.ROOT));
        notification.setMessage(request.reason() == null || request.reason().isBlank()
                ? "Your account status is now " + status
                : request.reason().trim());
        notification.setType("ACCOUNT");
        notificationRepository.save(notification);
    }

    private Long resolvePrimaryStoreId(UserAccount vendor) {
        return vendor.getStores().stream()
                .sorted(Comparator.comparing(Store::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Store::getId)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Vendor account has no assigned store"));
    }

    private UserAccount findAccount(Long id, String expectedRole) {
        UserAccount user = userRepository.findById(id).filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + id));
        if (!hasRole(user, expectedRole)) {
            throw new ResourceNotFoundException(expectedRole + " account not found: " + id);
        }
        return user;
    }

    private boolean hasRole(UserAccount user, String roleName) {
        return user.getRoles().stream().anyMatch(role -> roleName.equalsIgnoreCase(role.getName()));
    }

    private UserAccount applyAdminPasswordChange(UserAccount user, String newPassword, String auditAction) {
        accountPasswordService.applyPassword(user, newPassword, passwordEncoder);
        UserAccount saved = userRepository.save(user);
        auditLogService.record(auditAction, "USER", String.valueOf(saved.getId()), null, saved.getEmail());
        AppNotification notification = new AppNotification();
        notification.setUserId(saved.getId());
        notification.setTitle("Password updated");
        notification.setMessage("Your account password was updated by Super Admin");
        notification.setType("ACCOUNT");
        notificationRepository.save(notification);
        return saved;
    }

    private Map<String, Object> applyVendorImageUrl(UserAccount user, String imageUrl) {
        user.setImageUrl(imageUrl);
        user.getStores().forEach(store -> store.setImageUrl(imageUrl));
        storeRepository.saveAll(user.getStores());
        return vendorDto(userRepository.save(user));
    }

    private Map<String, Object> accountDto(UserAccount user) {
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("id", user.getId());
        result.put("name", user.getFullName());
        result.put("email", user.getEmail());
        result.put("phone", user.getPhone() == null ? "" : user.getPhone());
        String img = FileStorageService.toAbsoluteUrl(user.getImageUrl());
        result.put("imageUrl", img == null ? "" : img);
        result.put("status", user.getAccountStatus());
        result.put("reason", user.getApprovalReason() == null ? "" : user.getApprovalReason());
        result.put("reviewedBy", user.getReviewedBy() == null ? "" : user.getReviewedBy());
        result.put("reviewedAt", user.getReviewedAt());
        result.put("createdAt", user.getCreatedAt());
        return result;
    }

    private record StoreMetrics(
            String category,
            BigDecimal inventoryValue,
            BigDecimal storeValue,
            BigDecimal estimatedStoreValue
    ) {}

    private Map<String, Object> vendorDto(UserAccount user) {
        Map<String, Object> result = accountDto(user);
        List<Store> stores = user.getStores().stream()
                .sorted(Comparator.comparing(Store::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<Map<String, Object>> storeDtos = new java.util.ArrayList<>(stores.size());
        StoreMetrics primaryMetrics = null;
        Store primaryStore = null;
        for (Store store : stores) {
            StoreMetrics metrics = computeStoreMetrics(store);
            if (primaryStore == null) {
                primaryStore = store;
                primaryMetrics = metrics;
            }
            storeDtos.add(storeDto(store, metrics));
        }

        String ownerName = user.getFullName() == null ? "" : user.getFullName();
        String storeName = primaryStore != null && primaryStore.getName() != null
                ? primaryStore.getName()
                : ownerName;
        String address = resolveVendorAddress(user, primaryStore);
        String category = primaryMetrics != null ? primaryMetrics.category() : "";
        BigDecimal inventoryValue = primaryMetrics != null ? primaryMetrics.inventoryValue() : BigDecimal.ZERO;
        BigDecimal storeValue = primaryMetrics != null ? primaryMetrics.storeValue() : BigDecimal.ZERO;
        BigDecimal estimatedStoreValue = primaryMetrics != null ? primaryMetrics.estimatedStoreValue() : BigDecimal.ZERO;
        String stateCode = primaryStore != null && primaryStore.getStateCode() != null ? primaryStore.getStateCode() : "";
        String gstin = primaryStore != null && primaryStore.getGstin() != null ? primaryStore.getGstin() : "";
        String userImageUrl = FileStorageService.toAbsoluteUrl(user.getImageUrl());
        if (userImageUrl == null) userImageUrl = "";
        String storeImageUrl = primaryStore != null ? FileStorageService.toAbsoluteUrl(primaryStore.getImageUrl()) : null;
        if (storeImageUrl == null) storeImageUrl = "";
        String effectiveImageUrl = !userImageUrl.isBlank() ? userImageUrl : storeImageUrl;

        result.put("ownerName", ownerName);
        result.put("password", accountPasswordService.revealPassword(user));
        result.put("imageUrl", effectiveImageUrl);
        result.put("storeImageUrl", !storeImageUrl.isBlank() ? storeImageUrl : effectiveImageUrl);
        result.put("storeId", primaryStore != null ? primaryStore.getId() : null);
        result.put("storeName", storeName);
        result.put("category", category);
        result.put("businessCategory", category);
        result.put("address", address);
        result.put("businessAddress", address);
        result.put("stateCode", stateCode);
        result.put("gstin", gstin);
        result.put("storeValue", storeValue);
        result.put("estimatedStoreValue", estimatedStoreValue);
        result.put("inventoryValue", inventoryValue);
        result.put("stores", storeDtos);
        return result;
    }

    private StoreMetrics computeStoreMetrics(Store store) {
        List<Product> products = productRepository.findAllByStoreIdAndDeletedFalseOrderByNameAsc(store.getId());
        String category = (store.getBusinessCategory() != null && !store.getBusinessCategory().isBlank())
                ? store.getBusinessCategory().trim()
                : products.stream()
                        .map(Product::getCategory)
                        .filter(c -> c != null && c.getName() != null && !c.getName().isBlank())
                        .map(c -> c.getName().trim())
                        .findFirst()
                        .orElse("");
        BigDecimal inventoryValue = products.stream()
                .map(p -> (p.getPrice() == null ? BigDecimal.ZERO : p.getPrice())
                        .multiply(BigDecimal.valueOf(p.getStockQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal explicitEstimate = store.getEstimatedStoreValue();
        BigDecimal storeValue = inventoryValue.compareTo(BigDecimal.ZERO) > 0
                ? inventoryValue
                : (explicitEstimate != null ? explicitEstimate : BigDecimal.ZERO);
        BigDecimal estimatedStoreValue = explicitEstimate != null ? explicitEstimate : inventoryValue;
        return new StoreMetrics(category, inventoryValue, storeValue, estimatedStoreValue);
    }

    private String resolveVendorAddress(UserAccount user, Store primaryStore) {
        if (primaryStore != null && primaryStore.getAddress() != null && !primaryStore.getAddress().isBlank()) {
            return primaryStore.getAddress();
        }
        if (user.getOrganization() != null && user.getOrganization().getAddress() != null
                && !user.getOrganization().getAddress().isBlank()) {
            return user.getOrganization().getAddress();
        }
        return "";
    }

    private Map<String, Object> storeDto(Store store, StoreMetrics metrics) {
        Map<String, Object> dto = new LinkedHashMap<>();
        String address = store.getAddress() == null ? "" : store.getAddress();
        dto.put("id", store.getId());
        dto.put("code", store.getCode());
        dto.put("name", store.getName());
        dto.put("storeName", store.getName());
        dto.put("category", metrics.category());
        dto.put("businessCategory", metrics.category());
        dto.put("address", address);
        dto.put("businessAddress", address);
        dto.put("stateCode", store.getStateCode() == null ? "" : store.getStateCode());
        dto.put("gstin", store.getGstin() == null ? "" : store.getGstin());
        dto.put("phone", store.getPhone() == null ? "" : store.getPhone());
        dto.put("email", store.getEmail() == null ? "" : store.getEmail());
        String storeImg = FileStorageService.toAbsoluteUrl(store.getImageUrl());
        dto.put("imageUrl", storeImg == null ? "" : storeImg);
        dto.put("status", store.getStatus());
        dto.put("storeValue", metrics.storeValue());
        dto.put("estimatedStoreValue", metrics.estimatedStoreValue());
        dto.put("inventoryValue", metrics.inventoryValue());
        dto.put("createdAt", store.getCreatedAt());
        return dto;
    }

    private Map<String, Object> marketplaceOrderDto(MarketplaceOrder order) {
        return Map.of("id", order.getId(), "orderNumber", order.getOrderNumber(),
                "customerId", order.getUser().getId(), "customerName", order.getUser().getFullName(),
                "status", order.getStatus(), "totalAmount", order.getTotalAmount(),
                "createdAt", order.getCreatedAt());
    }

    private Map<String, Object> posOrderDto(PosOrder order) {
        return Map.of(
                "id", order.getId(),
                "orderNumber", order.getOrderNumber(),
                "status", order.getStatus(),
                "paymentMethod", order.getPaymentMethod(),
                "totalAmount", order.getTotalAmount(),
                "storeId", order.getStoreId() == null ? 0L : order.getStoreId(),
                "cashierName", order.getCashierName() == null ? "" : order.getCashierName(),
                "createdAt", order.getCreatedAt()
        );
    }

    private Map<String, Object> disputeDto(ProductReturn item) {
        return Map.of(
                "id", item.getId(),
                "returnNumber", item.getReturnNumber(),
                "orderId", item.getOrderId(),
                "orderChannel", item.getOrderChannel() == null ? "POS" : item.getOrderChannel(),
                "status", item.getStatus(),
                "refundAmount", item.getRefundAmount(),
                "reason", item.getReason() == null ? "" : item.getReason(),
                "itemCount", item.getItems().size(),
                "createdAt", item.getCreatedAt()
        );
    }
}
