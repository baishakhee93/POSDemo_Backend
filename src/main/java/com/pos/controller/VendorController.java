package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.pos.entity.Brand;
import com.pos.entity.Category;
import com.pos.entity.Product;
import com.pos.entity.Role;
import com.pos.entity.StockMovement;
import com.pos.entity.Store;
import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.BrandRepository;
import com.pos.repository.ProductRepository;
import com.pos.repository.RoleRepository;
import com.pos.repository.StockMovementRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import com.pos.service.AccountDeletionService;
import com.pos.service.AccountPasswordService;
import com.pos.service.AuditLogService;
import com.pos.service.CategoryService;
import com.pos.service.FileStorageService;
import com.pos.service.MarketplaceService;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/vendor")
@Tag(name = "Vendor Portal", description = "Vendor-scoped staff, catalog, inventory, fulfillment, payouts, and account deletion")
public class VendorController {

    private final MarketplaceService marketplaceService;
    private final UserAccountRepository userRepository;
    private final StoreRepository storeRepository;
    private final RoleRepository roleRepository;
    private final ProductRepository productRepository;
    private final BrandRepository brandRepository;
    private final StockMovementRepository movementRepository;
    private final CategoryService categoryService;
    private final AccountDeletionService accountDeletionService;
    private final AuditLogService auditLogService;
    private final PasswordEncoder passwordEncoder;
    private final AccountPasswordService accountPasswordService;
    private final FileStorageService fileStorageService;
    private final ProductService productService;

    public record StaffRequest(@NotBlank String fullName, @NotBlank @Email String email, String phone, @NotBlank String password) {}
    public record StaffUpdateRequest(String fullName, String phone, Boolean active) {}
    public record StaffStatusRequest(@NotNull Boolean active) {}
    public record StockMovementRequest(@NotNull Long productId, @NotNull Integer quantityDelta, String reason) {}
    public record VendorPasswordChangeRequest(
            @JsonAlias({"oldPassword", "old_password", "current_password"}) @NotBlank String currentPassword,
            @JsonAlias({"password", "new_password"}) @NotBlank String newPassword
    ) {}
    public record VendorImageUrlRequest(
            @JsonAlias({"image", "logoUrl", "storeImage", "storeImageUrl", "avatarUrl"}) String imageUrl
    ) {}
    public record VendorStoreUpdateRequest(
            String name,
            String address,
            String stateCode,
            String gstin,
            String phone,
            String email,
            @JsonAlias({"category"}) String businessCategory,
            @JsonAlias({"storeValue", "estimatedValue", "inventoryValue"}) BigDecimal estimatedStoreValue,
            @JsonAlias({"image", "logoUrl", "storeImage", "storeImageUrl"}) String imageUrl
    ) {}
    public record VendorProductRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(max = 64) String sku,
            @Size(max = 64) String barcode,
            @Size(max = 1000) String description,
            @JsonAlias({"category", "category_id"}) Long categoryId,
            @JsonAlias({"brand", "brand_id"}) Long brandId,
            @NotNull @DecimalMin("0.00") BigDecimal price,
            @DecimalMin("0.00") BigDecimal costPrice,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal taxRatePercent,
            @NotNull @Min(0) @JsonAlias({"stock", "quantity"}) Integer stockQuantity,
            @Min(0) Integer lowStockThreshold,
            @Size(max = 1000) @JsonAlias({"imageUrl", "image", "imageLink"}) String imageUrls,
            @Size(max = 20) String hsnCode,
            Boolean taxInclusive,
            Boolean active
    ) {}
    public record VendorProductPatchRequest(
            @Size(max = 150) String name,
            @Size(max = 64) String sku,
            @Size(max = 64) String barcode,
            @Size(max = 1000) String description,
            @JsonAlias({"category", "category_id"}) Long categoryId,
            @JsonAlias({"brand", "brand_id"}) Long brandId,
            @DecimalMin("0.00") BigDecimal price,
            @DecimalMin("0.00") BigDecimal costPrice,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal taxRatePercent,
            @Min(0) @JsonAlias({"stock", "quantity"}) Integer stockQuantity,
            @Min(0) Integer lowStockThreshold,
            @Size(max = 1000) @JsonAlias({"imageUrl", "image", "imageLink"}) String imageUrls,
            @Size(max = 20) String hsnCode,
            Boolean taxInclusive,
            Boolean active
    ) {}

    public VendorController(
            MarketplaceService marketplaceService,
            UserAccountRepository userRepository,
            StoreRepository storeRepository,
            RoleRepository roleRepository,
            ProductRepository productRepository,
            BrandRepository brandRepository,
            StockMovementRepository movementRepository,
            CategoryService categoryService,
            AccountDeletionService accountDeletionService,
            AuditLogService auditLogService,
            PasswordEncoder passwordEncoder,
            AccountPasswordService accountPasswordService,
            FileStorageService fileStorageService,
            ProductService productService
    ) {
        this.marketplaceService = marketplaceService;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.roleRepository = roleRepository;
        this.productRepository = productRepository;
        this.brandRepository = brandRepository;
        this.movementRepository = movementRepository;
        this.categoryService = categoryService;
        this.accountDeletionService = accountDeletionService;
        this.auditLogService = auditLogService;
        this.passwordEncoder = passwordEncoder;
        this.accountPasswordService = accountPasswordService;
        this.fileStorageService = fileStorageService;
        this.productService = productService;
    }

    @GetMapping("/dashboard")
    @Transactional(readOnly = true)
    @Operation(summary = "Vendor sales and inventory overview")
    public Map<String, Object> dashboard() {
        Long storeId = marketplaceService.currentVendorStoreId();
        List<Product> products = productRepository.findAllByStoreIdAndDeletedFalseOrderByNameAsc(storeId);
        List<Map<String, Object>> orders = marketplaceService.vendorOrders(storeId);
        return Map.of(
                "storeId", storeId,
                "productCount", products.size(),
                "activeProductCount", products.stream().filter(Product::isActive).count(),
                "lowStockCount", products.stream().filter(p -> p.isActive() && p.getStockQuantity() <= p.getLowStockThreshold()).count(),
                "inventoryValue", products.stream().map(p -> p.getPrice().multiply(BigDecimal.valueOf(p.getStockQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add),
                "orderCount", orders.size(),
                "pendingOrders", orders.stream().filter(o -> "PLACED".equals(o.get("status"))).count()
        );
    }

    @PostMapping("/account/delete-request")
    @Operation(summary = "Vendor submits account deletion request to Super Admin")
    public ResponseEntity<Map<String, Object>> requestVendorDeletion(
            @RequestBody(required = false) ProfileController.DeleteAccountRequestBody body
    ) {
        marketplaceService.currentVendorStoreId();
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) throw new BadRequestException("Authentication is required");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountDeletionService.submitRequest(user, body != null ? body.reason() : null));
    }

    @GetMapping("/account/delete-request")
    @Operation(summary = "Get vendor account deletion request status")
    public Map<String, Object> getVendorDeletionStatus() {
        marketplaceService.currentVendorStoreId();
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) throw new BadRequestException("Authentication is required");
        return accountDeletionService.currentStatus(user);
    }

    @DeleteMapping("/account/delete-request")
    @Operation(summary = "Cancel pending vendor account deletion request")
    public Map<String, Object> cancelVendorDeletion() {
        marketplaceService.currentVendorStoreId();
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) throw new BadRequestException("Authentication is required");
        return accountDeletionService.cancelPending(user);
    }

    @GetMapping("/store")
    @Transactional(readOnly = true)
    @Operation(summary = "Get current vendor's store profile")
    public Map<String, Object> store() {
        Long storeId = marketplaceService.currentVendorStoreId();
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Store not found: " + storeId));
        return storeDto(store);
    }

    @RequestMapping(value = "/store", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Update current vendor's store profile")
    public Map<String, Object> updateStore(@RequestBody VendorStoreUpdateRequest request) {
        Long storeId = marketplaceService.currentVendorStoreId();
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Store not found: " + storeId));
        if (request.name() != null && !request.name().isBlank()) store.setName(request.name().trim());
        if (request.address() != null) store.setAddress(request.address().trim());
        if (request.stateCode() != null) store.setStateCode(request.stateCode().trim());
        if (request.gstin() != null) store.setGstin(request.gstin().trim());
        if (request.phone() != null) store.setPhone(request.phone().trim());
        if (request.email() != null) store.setEmail(request.email().trim().toLowerCase());
        if (request.businessCategory() != null) store.setBusinessCategory(normalizeOptional(request.businessCategory()));
        if (request.estimatedStoreValue() != null) {
            if (request.estimatedStoreValue().compareTo(BigDecimal.ZERO) < 0) {
                throw new BadRequestException("Estimated store value cannot be negative");
            }
            store.setEstimatedStoreValue(request.estimatedStoreValue());
        }
        if (request.imageUrl() != null) {
            store.setImageUrl(normalizeOptional(request.imageUrl()));
        }
        return storeDto(storeRepository.save(store));
    }

    @PostMapping(value = {"/store/image", "/image"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Upload vendor store or profile image")
    public Map<String, Object> uploadVendorImage(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        Long storeId = marketplaceService.currentVendorStoreId();
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Store not found: " + storeId));
        UserAccount user = auditLogService.getCurrentUserOrNull();
        String url = fileStorageService.storeImage(file, image, user);
        store.setImageUrl(url);
        if (user != null) {
            user.setImageUrl(url);
            userRepository.save(user);
        }
        return storeDto(storeRepository.save(store));
    }

    @RequestMapping(value = {"/store/image", "/image"}, method = {RequestMethod.PUT, RequestMethod.PATCH}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Update vendor store or profile image URL")
    public Map<String, Object> updateVendorImageUrl(@RequestBody VendorImageUrlRequest request) {
        Long storeId = marketplaceService.currentVendorStoreId();
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Store not found: " + storeId));
        String url = normalizeOptional(request.imageUrl());
        store.setImageUrl(url);
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user != null) {
            user.setImageUrl(url);
            userRepository.save(user);
        }
        return storeDto(storeRepository.save(store));
    }

    @RequestMapping(value = {"/password", "/change-password"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Vendor changes own account password")
    public Map<String, Object> changeOwnPassword(@Valid @RequestBody VendorPasswordChangeRequest request) {
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) {
            throw new BadRequestException("Authentication is required");
        }
        boolean isVendorAccount = user.getRoles().stream()
                .anyMatch(role -> "VENDOR".equalsIgnoreCase(role.getName()) || "VENDOR_STAFF".equalsIgnoreCase(role.getName()));
        if (!isVendorAccount) {
            throw new BadRequestException("Vendor account required");
        }
        accountPasswordService.changeOwnPassword(user, request.currentPassword(), request.newPassword(), passwordEncoder);
        userRepository.save(user);
        return Map.of("message", "Password changed successfully");
    }

    @GetMapping("/staff")
    @Transactional(readOnly = true)
    @Operation(summary = "List vendor staff")
    public List<Map<String, Object>> staff() {
        Long storeId = marketplaceService.currentVendorStoreId();
        return userRepository.findAllByStoresIdAndDeletedFalse(storeId).stream()
                .filter(user -> user.getRoles().stream().anyMatch(role -> "VENDOR_STAFF".equals(role.getName())))
                .map(this::staffDto).toList();
    }

    @PostMapping("/staff")
    @Transactional
    @Operation(summary = "Create vendor staff member")
    public ResponseEntity<Map<String, Object>> createStaff(@Valid @RequestBody StaffRequest request) {
        Long storeId = marketplaceService.currentVendorStoreId();
        if (userRepository.existsByEmailIgnoreCaseAndDeletedFalse(request.email().trim())) {
            throw new ConflictException("An account already exists for this email");
        }
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Store not found: " + storeId));
        Role role = roleRepository.findByNameIgnoreCase("VENDOR_STAFF").orElseGet(() -> {
            Role created = new Role();
            created.setName("VENDOR_STAFF");
            created.setDescription("Vendor store staff");
            created.setSystemRole(true);
            return roleRepository.save(created);
        });
        UserAccount user = new UserAccount();
        user.setFullName(request.fullName().trim());
        user.setEmail(request.email().trim().toLowerCase());
        user.setPhone(request.phone());
        accountPasswordService.applyPassword(user, request.password(), passwordEncoder);
        user.setAccountStatus("APPROVED");
        user.setRoles(new HashSet<>(Set.of(role)));
        user.setStores(new HashSet<>(Set.of(store)));
        return ResponseEntity.status(HttpStatus.CREATED).body(staffDto(userRepository.save(user)));
    }

    @PatchMapping("/staff/{id}")
    @Transactional
    @Operation(summary = "Enable or disable vendor staff member")
    public Map<String, Object> updateStaff(@PathVariable Long id, @Valid @RequestBody StaffStatusRequest request) {
        UserAccount user = scopedStaff(id);
        user.setActive(request.active());
        return staffDto(userRepository.save(user));
    }

    @PutMapping("/staff/{id}")
    @Transactional
    @Operation(summary = "Update vendor staff member details")
    public Map<String, Object> replaceStaff(@PathVariable Long id, @RequestBody StaffUpdateRequest request) {
        UserAccount user = scopedStaff(id);
        if (request.fullName() != null && !request.fullName().isBlank()) user.setFullName(request.fullName().trim());
        if (request.phone() != null) user.setPhone(request.phone().trim());
        if (request.active() != null) user.setActive(request.active());
        return staffDto(userRepository.save(user));
    }

    @DeleteMapping("/staff/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    @Operation(summary = "Soft delete vendor staff member")
    public void deleteStaff(@PathVariable Long id) {
        UserAccount user = scopedStaff(id);
        user.setDeleted(true);
        user.setActive(false);
        userRepository.save(user);
    }

    @GetMapping({"/products", "/products/search"})
    @Transactional(readOnly = true)
    @Operation(summary = "List or search vendor products")
    public List<Map<String, Object>> products(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean active
    ) {
        String term = (q != null && !q.isBlank()) ? q.trim().toLowerCase()
                : ((search != null && !search.isBlank()) ? search.trim().toLowerCase() : null);
        return productRepository.findAllByStoreIdAndDeletedFalseOrderByNameAsc(marketplaceService.currentVendorStoreId())
                .stream()
                .filter(p -> active == null || p.isActive() == active)
                .filter(p -> categoryId == null || (p.getCategory() != null && categoryId.equals(p.getCategory().getId())))
                .filter(p -> term == null
                        || (p.getName() != null && p.getName().toLowerCase().contains(term))
                        || (p.getSku() != null && p.getSku().toLowerCase().contains(term))
                        || (p.getBarcode() != null && p.getBarcode().toLowerCase().contains(term)))
                .map(this::vendorProductDto)
                .toList();
    }

    @PostMapping(value = {"/products", "/products/add"}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Add new vendor product (imageUrl may be empty or URL link)")
    public ResponseEntity<Map<String, Object>> createProduct(@Valid @RequestBody VendorProductRequest request) {
        Long storeId = marketplaceService.currentVendorStoreId();
        return ResponseEntity.status(HttpStatus.CREATED).body(persistVendorProduct(storeId, request));
    }

    @PostMapping(value = {"/products", "/products/add"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Add new vendor product via multipart/form-data with optional file upload or image URL")
    public ResponseEntity<Map<String, Object>> createProductMultipart(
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
            @RequestParam(required = false) String hsnCode,
            @RequestParam(required = false) Boolean taxInclusive,
            @RequestParam(required = false) String imageUrl,
            @RequestParam(required = false) String imageLink,
            @RequestParam(required = false) String imageUrls,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        Long storeId = marketplaceService.currentVendorStoreId();
        String resolvedImage = null;
        if ((file != null && !file.isEmpty()) || (image != null && !image.isEmpty())) {
            resolvedImage = fileStorageService.storeImage(file, image, auditLogService.getCurrentUserOrNull());
        } else {
            resolvedImage = normalizeOptional(imageUrl != null && !imageUrl.isBlank() ? imageUrl
                    : (imageLink != null && !imageLink.isBlank() ? imageLink : imageUrls));
        }
        VendorProductRequest request = new VendorProductRequest(
                name, sku, barcode, description, categoryId, brandId, price, costPrice,
                taxRatePercent, stockQuantity, lowStockThreshold, resolvedImage, hsnCode, taxInclusive, active
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(persistVendorProduct(storeId, request));
    }

    @PostMapping({"/products/bulk-import", "/products/bulk"})
    @Operation(summary = "Bulk add multiple vendor products")
    public ResponseEntity<Map<String, Object>> bulkImportProducts(@Valid @RequestBody List<VendorProductRequest> requests) {
        Long storeId = marketplaceService.currentVendorStoreId();
        List<Map<String, Object>> created = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (VendorProductRequest req : requests) {
            try {
                created.add(persistVendorProduct(storeId, req));
            } catch (Exception ex) {
                errors.add(req.sku() + ": " + ex.getMessage());
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of(
                        "importedCount", created.size(),
                        "errorCount", errors.size(),
                        "errors", errors,
                        "products", created
                ));
    }

    private Map<String, Object> persistVendorProduct(Long storeId, VendorProductRequest request) {
        String sku = request.sku().trim();
        String barcode = normalizeOptional(request.barcode());
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        if (barcode != null && productRepository.existsByBarcode(barcode)) {
            throw new ConflictException("Barcode already exists: " + barcode);
        }

        Product product = new Product();
        applyVendorProductFields(product, request, sku, barcode);
        product.setStoreId(storeId);
        Product persisted = productRepository.save(product);

        StockMovement opening = new StockMovement();
        opening.setProduct(persisted);
        opening.setStoreId(storeId);
        opening.setMovementType("OPENING_STOCK");
        opening.setQuantityDelta(persisted.getStockQuantity());
        opening.setBalanceAfter(persisted.getStockQuantity());
        opening.setReason("Initial vendor product stock");
        movementRepository.save(opening);
        return vendorProductDto(persisted);
    }

    @RequestMapping(value = "/products/{id}", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Update scoped vendor product (supports full or partial payload)")
    public Map<String, Object> updateProduct(@PathVariable Long id, @Valid @RequestBody VendorProductPatchRequest request) {
        Product product = scopedProduct(id);
        int previousStock = product.getStockQuantity();

        if (request.name() != null && !request.name().isBlank()) {
            product.setName(request.name().trim());
        }
        if (request.sku() != null && !request.sku().isBlank()) {
            String sku = request.sku().trim();
            if (!product.getSku().equalsIgnoreCase(sku) && productRepository.existsBySkuIgnoreCase(sku)) {
                throw new ConflictException("SKU already exists: " + sku);
            }
            product.setSku(sku);
        }
        if (request.barcode() != null) {
            String barcode = normalizeOptional(request.barcode());
            if (barcode != null && !barcode.equals(product.getBarcode()) && productRepository.existsByBarcode(barcode)) {
                throw new ConflictException("Barcode already exists: " + barcode);
            }
            product.setBarcode(barcode);
        }
        if (request.description() != null) product.setDescription(request.description());
        if (request.categoryId() != null) product.setCategory(categoryService.getCategoryEntity(request.categoryId()));
        if (request.brandId() != null) product.setBrand(resolveBrand(request.brandId()));
        if (request.price() != null) product.setPrice(request.price());
        if (request.costPrice() != null) product.setCostPrice(request.costPrice());
        if (request.taxRatePercent() != null) product.setTaxRatePercent(request.taxRatePercent());
        if (request.stockQuantity() != null) product.setStockQuantity(request.stockQuantity());
        if (request.lowStockThreshold() != null) product.setLowStockThreshold(request.lowStockThreshold());
        if (request.imageUrls() != null) product.setImageUrls(normalizeOptional(request.imageUrls()));
        if (request.hsnCode() != null) product.setHsnCode(normalizeOptional(request.hsnCode()));
        if (request.taxInclusive() != null) product.setTaxInclusive(request.taxInclusive());
        if (request.active() != null) product.setActive(request.active());

        return saveUpdatedVendorProduct(product, previousStock, "Stock changed with product update");
    }

    @PostMapping(value = {"/products/{id}/image", "/products/{id}/images"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Upload image file for scoped vendor product")
    public Map<String, Object> uploadProductImage(
            @PathVariable Long id,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        Product product = scopedProduct(id);
        UserAccount user = auditLogService.getCurrentUserOrNull();
        String url = fileStorageService.storeImage(file, image, user);
        String existing = product.getImageUrls();
        product.setImageUrls(existing == null || existing.isBlank() ? url : existing + "," + url);
        return vendorProductDto(productRepository.save(product));
    }

    @PostMapping(value = {"/products/{id}/image", "/products/{id}/images"}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Attach image URL to scoped vendor product")
    public Map<String, Object> attachProductImageUrl(
            @PathVariable Long id,
            @RequestBody VendorImageUrlRequest request
    ) {
        Product product = scopedProduct(id);
        String url = normalizeOptional(request.imageUrl());
        if (url != null) {
            String existing = product.getImageUrls();
            product.setImageUrls(existing == null || existing.isBlank() ? url : existing + "," + url);
        }
        return vendorProductDto(productRepository.save(product));
    }

    @GetMapping("/products/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Get scoped vendor product details")
    public Map<String, Object> product(@PathVariable Long id) {
        return vendorProductDto(scopedProduct(id));
    }

    @PatchMapping("/products/{id}/status")
    @Transactional
    @Operation(summary = "Activate or deactivate scoped vendor product")
    public Map<String, Object> toggleProductStatus(@PathVariable Long id, @Valid @RequestBody StaffStatusRequest request) {
        Product product = scopedProduct(id);
        product.setActive(request.active());
        return vendorProductDto(productRepository.save(product));
    }

    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    @Operation(summary = "Delete scoped vendor product")
    public void deactivateProduct(@PathVariable Long id) {
        Product product = scopedProduct(id);
        product.setDeleted(true);
        product.setActive(false);
        productRepository.save(product);
        auditLogService.record("VENDOR_PRODUCT_DELETED", "PRODUCT", String.valueOf(id), product.getStoreId(), product.getSku());
    }

    @GetMapping("/inventory")
    @Transactional(readOnly = true)
    @Operation(summary = "View vendor inventory")
    public List<Map<String, Object>> inventory() {
        return productRepository.findAllByStoreIdAndDeletedFalseOrderByNameAsc(marketplaceService.currentVendorStoreId()).stream()
                .map(product -> Map.<String, Object>of(
                        "productId", product.getId(), "name", product.getName(), "sku", product.getSku(),
                        "stockQuantity", product.getStockQuantity(), "lowStockThreshold", product.getLowStockThreshold()
                )).toList();
    }

    @GetMapping("/stock-movements")
    @Transactional(readOnly = true)
    @Operation(summary = "View vendor stock history")
    public List<Map<String, Object>> stockMovements() {
        Long storeId = marketplaceService.currentVendorStoreId();
        return movementRepository.findAll().stream()
                .filter(movement -> storeId.equals(movement.getStoreId()))
                .sorted((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()))
                .map(movement -> Map.<String, Object>of(
                        "id", movement.getId(), "productId", movement.getProduct().getId(),
                        "movementType", movement.getMovementType(), "quantityDelta", movement.getQuantityDelta(),
                        "balanceAfter", movement.getBalanceAfter(), "reason", movement.getReason() == null ? "" : movement.getReason(),
                        "createdAt", movement.getCreatedAt()
                )).toList();
    }

    @PostMapping("/stock-movements")
    @Transactional
    @Operation(summary = "Record vendor stock adjustment")
    public Map<String, Object> recordStockMovement(@Valid @RequestBody StockMovementRequest request) {
        Long storeId = marketplaceService.currentVendorStoreId();
        Product product = scopedProduct(request.productId());
        int nextBalance = product.getStockQuantity() + request.quantityDelta();
        if (nextBalance < 0) throw new BadRequestException("Stock quantity cannot become negative");
        product.setStockQuantity(nextBalance);
        productRepository.save(product);
        StockMovement movement = new StockMovement();
        movement.setProduct(product);
        movement.setStoreId(storeId);
        movement.setMovementType(request.quantityDelta() >= 0 ? "VENDOR_STOCK_IN" : "VENDOR_STOCK_OUT");
        movement.setQuantityDelta(request.quantityDelta());
        movement.setBalanceAfter(nextBalance);
        movement.setReason(request.reason());
        StockMovement saved = movementRepository.save(movement);
        return Map.of("id", saved.getId(), "productId", product.getId(), "quantityDelta", saved.getQuantityDelta(),
                "balanceAfter", saved.getBalanceAfter(), "createdAt", saved.getCreatedAt());
    }

    @GetMapping("/orders")
    @Operation(summary = "List vendor fulfillment orders")
    public List<Map<String, Object>> orders() {
        return marketplaceService.vendorOrders(marketplaceService.currentVendorStoreId());
    }

    @GetMapping("/orders/{id}")
    @Operation(summary = "Get vendor fulfillment order")
    public Map<String, Object> order(@PathVariable Long id) {
        return marketplaceService.vendorOrder(id, marketplaceService.currentVendorStoreId());
    }

    @PostMapping("/orders/{id}/transitions")
    @Operation(summary = "Update vendor fulfillment status and tracking")
    public Map<String, Object> transition(
            @PathVariable Long id,
            @Valid @RequestBody MarketplaceService.VendorTransitionRequest request
    ) {
        return marketplaceService.transitionVendorOrder(id, marketplaceService.currentVendorStoreId(), request);
    }

    @GetMapping("/payouts")
    @Operation(summary = "List vendor settlement ledger entries")
    public List<Map<String, Object>> payouts() {
        return marketplaceService.payouts(marketplaceService.currentVendorStoreId());
    }

    private Product scopedProduct(Long id) {
        Long storeId = marketplaceService.currentVendorStoreId();
        return productRepository.findById(id)
                .filter(product -> !product.isDeleted() && storeId.equals(product.getStoreId()))
                .orElseThrow(() -> new ResourceNotFoundException("Vendor product not found: " + id));
    }

    private void applyVendorProductFields(Product product, VendorProductRequest request, String sku, String barcode) {
        Category category = request.categoryId() != null ? categoryService.getCategoryEntity(request.categoryId()) : null;
        Brand brand = request.brandId() != null ? resolveBrand(request.brandId()) : null;
        product.setName(request.name().trim());
        product.setSku(sku);
        product.setBarcode(barcode);
        product.setDescription(request.description());
        product.setCategory(category);
        product.setBrand(brand);
        product.setPrice(request.price());
        product.setCostPrice(request.costPrice() != null ? request.costPrice() : BigDecimal.ZERO);
        product.setTaxRatePercent(request.taxRatePercent() != null ? request.taxRatePercent() : BigDecimal.ZERO);
        product.setStockQuantity(request.stockQuantity());
        product.setLowStockThreshold(request.lowStockThreshold() != null ? request.lowStockThreshold() : 10);
        if (request.imageUrls() != null) product.setImageUrls(normalizeOptional(request.imageUrls()));
        if (request.hsnCode() != null) product.setHsnCode(normalizeOptional(request.hsnCode()));
        if (request.taxInclusive() != null) product.setTaxInclusive(request.taxInclusive());
        if (request.active() != null) product.setActive(request.active());
    }

    private Map<String, Object> saveUpdatedVendorProduct(Product product, int previousStock, String movementReason) {
        Product saved = productRepository.save(product);
        int delta = saved.getStockQuantity() - previousStock;
        if (delta != 0) {
            StockMovement movement = new StockMovement();
            movement.setProduct(saved);
            movement.setStoreId(saved.getStoreId());
            movement.setMovementType(delta > 0 ? "VENDOR_STOCK_IN" : "VENDOR_STOCK_OUT");
            movement.setQuantityDelta(delta);
            movement.setBalanceAfter(saved.getStockQuantity());
            movement.setReason(movementReason);
            movementRepository.save(movement);
        }
        return vendorProductDto(saved);
    }

    private Brand resolveBrand(Long brandId) {
        return brandRepository.findById(brandId)
                .orElseThrow(() -> new ResourceNotFoundException("Brand not found: " + brandId));
    }

    private String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private Map<String, Object> vendorProductDto(Product product) {
        Category category = product.getCategory();
        Brand brand = product.getBrand();
        boolean lowStock = product.isActive() && product.getStockQuantity() <= product.getLowStockThreshold();
        ProductService.StoreOwnerInfo owner = productService.resolveStoreOwnerInfo(product.getStoreId());
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", product.getId());
        dto.put("storeId", product.getStoreId());
        dto.put("storeName", owner.storeName());
        dto.put("vendorId", owner.vendorId());
        dto.put("vendorName", owner.vendorName());
        dto.put("name", product.getName());
        dto.put("sku", product.getSku());
        dto.put("barcode", product.getBarcode());
        dto.put("description", product.getDescription());
        dto.put("categoryId", category != null ? category.getId() : null);
        dto.put("categoryName", category != null ? category.getName() : null);
        dto.put("brandId", brand != null ? brand.getId() : null);
        dto.put("brandName", brand != null ? brand.getName() : null);
        dto.put("hsnCode", product.getHsnCode());
        dto.put("taxInclusive", product.isTaxInclusive());
        dto.put("price", product.getPrice());
        dto.put("costPrice", product.getCostPrice());
        dto.put("taxRatePercent", product.getTaxRatePercent());
        dto.put("stockQuantity", product.getStockQuantity());
        dto.put("lowStockThreshold", product.getLowStockThreshold());
        dto.put("lowStock", lowStock);
        String rawImages = FileStorageService.toAbsoluteUrl(product.getImageUrls());
        String primaryImage = FileStorageService.firstImageUrl(rawImages);
        dto.put("imageUrl", primaryImage);
        dto.put("imageUrls", rawImages);
        dto.put("active", product.isActive());
        dto.put("createdAt", product.getCreatedAt());
        dto.put("updatedAt", product.getUpdatedAt());
        return dto;
    }

    private UserAccount scopedStaff(Long id) {
        Long storeId = marketplaceService.currentVendorStoreId();
        return userRepository.findById(id)
                .filter(candidate -> !candidate.isDeleted()
                        && candidate.getStores().stream().anyMatch(store -> store.getId().equals(storeId))
                        && candidate.getRoles().stream().anyMatch(role -> "VENDOR_STAFF".equals(role.getName())))
                .orElseThrow(() -> new ResourceNotFoundException("Vendor staff member not found: " + id));
    }

    private Map<String, Object> storeDto(Store store) {
        String category = store.getBusinessCategory() == null ? "" : store.getBusinessCategory();
        BigDecimal inventoryValue = productRepository.findAllByStoreIdAndDeletedFalseOrderByNameAsc(store.getId())
                .stream()
                .map(p -> (p.getPrice() == null ? BigDecimal.ZERO : p.getPrice())
                        .multiply(BigDecimal.valueOf(p.getStockQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal estimatedStoreValue = store.getEstimatedStoreValue() != null
                ? store.getEstimatedStoreValue()
                : inventoryValue;
        BigDecimal storeValue = inventoryValue.compareTo(BigDecimal.ZERO) > 0
                ? inventoryValue
                : estimatedStoreValue;
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", store.getId());
        dto.put("code", store.getCode());
        dto.put("name", store.getName());
        dto.put("storeName", store.getName());
        dto.put("address", store.getAddress() == null ? "" : store.getAddress());
        dto.put("businessAddress", store.getAddress() == null ? "" : store.getAddress());
        dto.put("category", category);
        dto.put("businessCategory", category);
        dto.put("stateCode", store.getStateCode() == null ? "" : store.getStateCode());
        dto.put("gstin", store.getGstin() == null ? "" : store.getGstin());
        dto.put("phone", store.getPhone() == null ? "" : store.getPhone());
        dto.put("email", store.getEmail() == null ? "" : store.getEmail());
        String storeImg = FileStorageService.toAbsoluteUrl(store.getImageUrl());
        dto.put("imageUrl", storeImg == null ? "" : storeImg);
        dto.put("status", store.getStatus());
        dto.put("storeValue", storeValue);
        dto.put("estimatedStoreValue", estimatedStoreValue);
        dto.put("inventoryValue", inventoryValue);
        dto.put("createdAt", store.getCreatedAt());
        return dto;
    }

    private Map<String, Object> staffDto(UserAccount user) {
        return Map.of("id", user.getId(), "fullName", user.getFullName(), "email", user.getEmail(),
                "phone", user.getPhone() == null ? "" : user.getPhone(),
                "imageUrl", user.getImageUrl() == null ? "" : user.getImageUrl(),
                "active", user.isActive(),
                "createdAt", user.getCreatedAt());
    }
}
