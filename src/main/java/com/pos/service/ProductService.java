package com.pos.service;

import com.pos.dto.ProductDtos.ProductPatchRequest;
import com.pos.dto.ProductDtos.ProductRequest;
import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.dto.ProductDtos.StockAdjustmentRequest;
import com.pos.entity.Category;
import com.pos.entity.Product;
import com.pos.entity.Store;
import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.BrandRepository;
import com.pos.repository.ProductRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryService categoryService;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Autowired(required = false)
    private BrandRepository brandRepository;

    @Autowired(required = false)
    private StoreRepository storeRepository;

    @Autowired(required = false)
    private UserAccountRepository userAccountRepository;

    public record StoreOwnerInfo(Long storeId, String storeName, Long vendorId, String vendorName) {}

    public ProductService(ProductRepository productRepository, CategoryService categoryService) {
        this.productRepository = productRepository;
        this.categoryService = categoryService;
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> search(String search, Long categoryId, Boolean active, Pageable pageable) {
        return search(search, categoryId, active, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<ProductResponse> search(
            String search,
            Long categoryId,
            Boolean active,
            Long storeId,
            Long vendorId,
            Pageable pageable
    ) {
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        Long vendorStoreId = resolveVendorStoreIdIfVendor().orElse(null);
        Long effectiveStoreId = vendorStoreId != null
                ? vendorStoreId
                : (storeId != null ? storeId : (vendorId != null ? resolveStoreIdForVendorUser(vendorId) : null));
        Page<Product> page = effectiveStoreId != null
                ? productRepository.searchProductsByStore(effectiveStoreId, normalizedSearch, categoryId, active, pageable)
                : productRepository.searchProducts(normalizedSearch, categoryId, active, pageable);
        return page.map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public ProductResponse findById(Long id) {
        return toResponse(getProductEntity(id));
    }

    @Transactional(readOnly = true)
    public ProductResponse findByBarcode(String barcode) {
        Product product = productRepository.findByBarcode(barcode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found for barcode: " + barcode));
        ensureAccessibleByCurrentActor(product);
        return toResponse(product);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> findLowStock() {
        Long vendorStoreId = resolveVendorStoreIdIfVendor().orElse(null);
        return productRepository.findLowStockProducts().stream()
                .filter(p -> !p.isDeleted() && (vendorStoreId == null || vendorStoreId.equals(p.getStoreId())))
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        String sku = request.sku().trim();
        String barcode = normalizeOptional(request.barcode());

        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        if (barcode != null && productRepository.existsByBarcode(barcode)) {
            throw new ConflictException("Barcode already exists: " + barcode);
        }

        Product product = new Product();
        applyRequest(product, request, sku, barcode);
        Long vendorStoreId = resolveVendorStoreIdIfVendor().orElse(null);
        if (vendorStoreId != null) {
            product.setStoreId(vendorStoreId);
        } else if (request.storeId() != null) {
            product.setStoreId(request.storeId());
        } else if (request.vendorId() != null) {
            product.setStoreId(resolveStoreIdForVendorUser(request.vendorId()));
        }
        return toResponse(productRepository.save(product));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> listForStore(Long storeId) {
        return productRepository.findAllByStoreIdAndDeletedFalseOrderByNameAsc(storeId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ProductResponse createForStore(Long storeId, ProductRequest request) {
        String sku = request.sku().trim();
        String barcode = normalizeOptional(request.barcode());
        if (productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        if (barcode != null && productRepository.existsByBarcode(barcode)) {
            throw new ConflictException("Barcode already exists: " + barcode);
        }
        Product product = new Product();
        applyRequest(product, request, sku, barcode);
        product.setStoreId(storeId);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse patchForStore(Long storeId, Long productId, ProductPatchRequest request) {
        Product product = getScopedStoreProduct(storeId, productId);
        applyPatchFields(product, request);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public void deleteForStore(Long storeId, Long productId) {
        Product product = getScopedStoreProduct(storeId, productId);
        product.setDeleted(true);
        product.setActive(false);
        productRepository.save(product);
    }

    private Product getScopedStoreProduct(Long storeId, Long productId) {
        return productRepository.findById(productId)
                .filter(p -> !p.isDeleted() && storeId.equals(p.getStoreId()))
                .orElseThrow(() -> new ResourceNotFoundException("Vendor product not found: " + productId));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = getProductEntity(id);
        String sku = request.sku().trim();
        String barcode = normalizeOptional(request.barcode());

        if (!product.getSku().equalsIgnoreCase(sku) && productRepository.existsBySkuIgnoreCase(sku)) {
            throw new ConflictException("SKU already exists: " + sku);
        }
        if (barcode != null && !barcode.equals(product.getBarcode()) && productRepository.existsByBarcode(barcode)) {
            throw new ConflictException("Barcode already exists: " + barcode);
        }

        applyRequest(product, request, sku, barcode);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse patch(Long id, ProductPatchRequest request) {
        Product product = getProductEntity(id);
        applyPatchFields(product, request);
        return toResponse(productRepository.save(product));
    }

    private void applyPatchFields(Product product, ProductPatchRequest request) {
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
        if (request.brandId() != null && brandRepository != null) {
            product.setBrand(brandRepository.findById(request.brandId())
                    .orElseThrow(() -> new ResourceNotFoundException("Brand not found: " + request.brandId())));
        }
        if (request.price() != null) product.setPrice(request.price());
        if (request.costPrice() != null) product.setCostPrice(request.costPrice());
        if (request.taxRatePercent() != null) product.setTaxRatePercent(request.taxRatePercent());
        if (request.stockQuantity() != null) product.setStockQuantity(request.stockQuantity());
        if (request.lowStockThreshold() != null) product.setLowStockThreshold(request.lowStockThreshold());
        if (request.imageUrls() != null) product.setImageUrls(normalizeOptional(request.imageUrls()));
        if (request.hsnCode() != null) product.setHsnCode(normalizeOptional(request.hsnCode()));
        if (request.taxInclusive() != null) product.setTaxInclusive(request.taxInclusive());
        if (request.active() != null) product.setActive(request.active());
    }

    @Transactional
    public ProductResponse updateStatus(Long id, boolean active) {
        Product product = getProductEntity(id);
        product.setActive(active);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public ProductResponse adjustStock(Long id, StockAdjustmentRequest request) {
        Product product = getProductEntity(id);
        int updated = product.getStockQuantity() + request.delta();
        if (updated < 0) {
            throw new BadRequestException(
                    "Insufficient stock for SKU " + product.getSku()
                            + ". Available: " + product.getStockQuantity()
                            + ", adjustment: " + request.delta()
            );
        }
        product.setStockQuantity(updated);
        return toResponse(productRepository.save(product));
    }

    @Transactional
    public void deactivate(Long id) {
        Product product = getProductEntity(id);
        product.setDeleted(true);
        product.setActive(false);
        productRepository.save(product);
    }

    public Product getProductEntity(Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        ensureAccessibleByCurrentActor(product);
        return product;
    }

    public void ensureAccessibleByCurrentActor(Product product) {
        if (product.isDeleted()) {
            throw new ResourceNotFoundException("Product not found: " + product.getId());
        }
        Long vendorStoreId = resolveVendorStoreIdIfVendor().orElse(null);
        if (vendorStoreId != null && !vendorStoreId.equals(product.getStoreId())) {
            throw new ResourceNotFoundException("Product not found: " + product.getId());
        }
    }

    public Optional<Long> resolveVendorStoreIdIfVendor() {
        if (auditLogService == null) {
            return Optional.empty();
        }
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) {
            return Optional.empty();
        }
        boolean isVendor = user.getRoles().stream()
                .anyMatch(r -> "VENDOR".equalsIgnoreCase(r.getName()) || "VENDOR_STAFF".equalsIgnoreCase(r.getName()));
        if (!isVendor) {
            return Optional.empty();
        }
        if (!user.isActive() || !"APPROVED".equals(user.getAccountStatus())) {
            throw new BadRequestException("Account must be approved to perform this action");
        }
        Long storeId = user.getStores().stream()
                .sorted(Comparator.comparing(Store::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Store::getId)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Vendor account has no assigned store"));
        return Optional.of(storeId);
    }

    public Long resolveStoreIdForVendorUser(Long vendorUserId) {
        if (userAccountRepository == null) {
            throw new BadRequestException("User repository is not configured");
        }
        UserAccount vendor = userAccountRepository.findById(vendorUserId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Vendor account not found: " + vendorUserId));
        boolean isVendor = vendor.getRoles().stream()
                .anyMatch(r -> "VENDOR".equalsIgnoreCase(r.getName()) || "VENDOR_STAFF".equalsIgnoreCase(r.getName()));
        if (!isVendor) {
            throw new ResourceNotFoundException("Vendor account not found: " + vendorUserId);
        }
        return vendor.getStores().stream()
                .sorted(Comparator.comparing(Store::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(Store::getId)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Vendor account has no assigned store"));
    }

    public StoreOwnerInfo resolveStoreOwnerInfo(Long storeId) {
        if (storeId == null) {
            return new StoreOwnerInfo(null, null, null, null);
        }
        String storeName = storeRepository != null
                ? storeRepository.findById(storeId).map(Store::getName).orElse(null)
                : null;
        UserAccount owner = userAccountRepository != null
                ? userAccountRepository.findAllByStoresIdAndDeletedFalse(storeId).stream()
                        .filter(u -> u.getRoles().stream().anyMatch(r -> "VENDOR".equalsIgnoreCase(r.getName())))
                        .sorted(Comparator.comparing(UserAccount::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                        .findFirst()
                        .orElse(null)
                : null;
        return new StoreOwnerInfo(
                storeId,
                storeName,
                owner != null ? owner.getId() : null,
                owner != null ? owner.getFullName() : null
        );
    }

    private void applyRequest(Product product, ProductRequest request, String sku, String barcode) {
        product.setName(request.name().trim());
        product.setSku(sku);
        product.setBarcode(barcode);
        if (request.description() != null || product.getId() == null) {
            product.setDescription(normalizeOptional(request.description()));
        }
        if (request.categoryId() != null) {
            product.setCategory(categoryService.getCategoryEntity(request.categoryId()));
        }
        if (request.brandId() != null && brandRepository != null) {
            product.setBrand(brandRepository.findById(request.brandId())
                    .orElseThrow(() -> new ResourceNotFoundException("Brand not found: " + request.brandId())));
        }
        product.setPrice(request.price());
        product.setCostPrice(request.costPrice() != null ? request.costPrice() : BigDecimal.ZERO);
        product.setTaxRatePercent(request.taxRatePercent() != null ? request.taxRatePercent() : BigDecimal.ZERO);
        product.setStockQuantity(request.stockQuantity());
        product.setLowStockThreshold(request.lowStockThreshold() != null ? request.lowStockThreshold() : 10);
        if (request.imageUrls() != null) {
            product.setImageUrls(normalizeOptional(request.imageUrls()));
        }
        if (request.hsnCode() != null) {
            product.setHsnCode(normalizeOptional(request.hsnCode()));
        }
        if (request.taxInclusive() != null) {
            product.setTaxInclusive(request.taxInclusive());
        }
        if (request.active() != null) {
            product.setActive(request.active());
        }
    }

    private String normalizeOptional(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    public ProductResponse toResponse(Product product) {
        Category category = product.getCategory();
        com.pos.entity.Brand brand = product.getBrand();
        boolean lowStock = product.isActive() && product.getStockQuantity() <= product.getLowStockThreshold();
        StoreOwnerInfo owner = resolveStoreOwnerInfo(product.getStoreId());
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getSku(),
                product.getBarcode(),
                product.getDescription(),
                category != null ? category.getId() : null,
                category != null ? category.getName() : null,
                brand != null ? brand.getId() : null,
                brand != null ? brand.getName() : null,
                product.getPrice(),
                product.getCostPrice(),
                product.getTaxRatePercent(),
                product.getStockQuantity(),
                product.getLowStockThreshold(),
                lowStock,
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                product.getStoreId(),
                owner.storeName(),
                owner.vendorId(),
                owner.vendorName(),
                FileStorageService.toAbsoluteUrl(product.getImageUrls())
        );
    }
}
