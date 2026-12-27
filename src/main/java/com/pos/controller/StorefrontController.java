package com.pos.controller;

import com.pos.dto.CategoryDtos.CategoryResponse;
import com.pos.entity.Brand;
import com.pos.entity.Category;
import com.pos.entity.Product;
import com.pos.entity.ProductReview;
import com.pos.entity.Store;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.BrandRepository;
import com.pos.repository.CategoryRepository;
import com.pos.repository.ProductRepository;
import com.pos.repository.ProductReviewRepository;
import com.pos.repository.StoreRepository;
import com.pos.service.CategoryService;
import com.pos.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@RestController
@RequestMapping("/api/v1/storefront")
@Tag(name = "Storefront", description = "Guest-accessible catalog, search, categories, brands, and product details")
public class StorefrontController {

    private final ProductRepository productRepository;
    private final ProductReviewRepository reviewRepository;
    private final CategoryService categoryService;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final StoreRepository storeRepository;

    public StorefrontController(
            ProductRepository productRepository,
            ProductReviewRepository reviewRepository,
            CategoryService categoryService,
            CategoryRepository categoryRepository,
            BrandRepository brandRepository,
            StoreRepository storeRepository
    ) {
        this.productRepository = productRepository;
        this.reviewRepository = reviewRepository;
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.brandRepository = brandRepository;
        this.storeRepository = storeRepository;
    }

    @GetMapping("/products")
    @Transactional(readOnly = true)
    @Operation(summary = "Browse active storefront products from approved vendor stores and platform catalog")
    public Page<Map<String, Object>> products(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long brandId,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        return productRepository.searchStorefrontProducts(normalizedSearch, categoryId, brandId, pageable)
                .map(product -> toStorefrontProduct(product, false));
    }

    @GetMapping("/products/search")
    @Transactional(readOnly = true)
    @Operation(summary = "Search active storefront products by name, SKU, description, or barcode")
    public Page<Map<String, Object>> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long brandId,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        String query = (q != null && !q.isBlank()) ? q.trim()
                : ((search != null && !search.isBlank()) ? search.trim() : null);
        return productRepository.searchStorefrontProducts(query, categoryId, brandId, pageable)
                .map(product -> toStorefrontProduct(product, false));
    }

    @GetMapping("/products/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Get active storefront product details with rating aggregate and reviews")
    public Map<String, Object> productDetail(@PathVariable Long id) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found: " + id));
        if (!isStorefrontVisible(product)) {
            throw new ResourceNotFoundException("Product not found: " + id);
        }
        return toStorefrontProduct(product, true);
    }

    @GetMapping("/categories")
    @Transactional(readOnly = true)
    @Operation(summary = "List storefront categories")
    public List<CategoryResponse> categories() {
        return categoryService.findAll();
    }

    @GetMapping("/categories/tree")
    @Transactional(readOnly = true)
    @Operation(summary = "Get storefront category hierarchy tree")
    public List<CategoryController.CategoryTreeNode> categoryTree() {
        List<Category> all = categoryRepository.findAll();
        Map<Long, List<Category>> byParent = new HashMap<>();
        for (Category category : all) {
            byParent.computeIfAbsent(category.getParentId(), k -> new ArrayList<>()).add(category);
        }
        return buildNodes(null, byParent);
    }

    @GetMapping("/brands")
    @Transactional(readOnly = true)
    @Operation(summary = "List active storefront brands")
    public List<Map<String, Object>> brands() {
        return brandRepository.findAll().stream()
                .filter(Brand::isActive)
                .map(brand -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", brand.getId());
                    row.put("name", brand.getName());
                    row.put("description", brand.getDescription() == null ? "" : brand.getDescription());
                    row.put("active", brand.isActive());
                    return row;
                })
                .toList();
    }

    private boolean isStorefrontVisible(Product product) {
        if (product.isDeleted() || !product.isActive()) {
            return false;
        }
        if (product.getStoreId() == null) {
            return true;
        }
        return storeRepository.findById(product.getStoreId())
                .map(store -> "ACTIVE".equalsIgnoreCase(store.getStatus())
                        || "APPROVED".equalsIgnoreCase(store.getStatus()))
                .orElse(false);
    }

    private List<CategoryController.CategoryTreeNode> buildNodes(Long parentId, Map<Long, List<Category>> byParent) {
        return byParent.getOrDefault(parentId, List.of()).stream()
                .map(c -> new CategoryController.CategoryTreeNode(
                        c.getId(),
                        c.getName(),
                        c.getDescription(),
                        c.getParentId(),
                        buildNodes(c.getId(), byParent)
                ))
                .toList();
    }

    private Map<String, Object> toStorefrontProduct(Product product, boolean includeReviews) {
        List<ProductReview> reviews = reviewRepository.findAllByProductIdOrderByCreatedAtDesc(product.getId());
        double average = reviews.isEmpty()
                ? 0.0
                : BigDecimal.valueOf(reviews.stream().mapToInt(ProductReview::getRating).average().orElse(0.0))
                        .setScale(2, RoundingMode.HALF_UP)
                        .doubleValue();

        Store store = product.getStoreId() == null
                ? null
                : storeRepository.findById(product.getStoreId()).orElse(null);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", product.getId());
        payload.put("name", product.getName());
        payload.put("sku", product.getSku());
        payload.put("barcode", product.getBarcode());
        payload.put("description", product.getDescription());
        payload.put("categoryId", product.getCategory() != null ? product.getCategory().getId() : null);
        payload.put("categoryName", product.getCategory() != null ? product.getCategory().getName() : null);
        payload.put("brandId", product.getBrand() != null ? product.getBrand().getId() : null);
        payload.put("brandName", product.getBrand() != null ? product.getBrand().getName() : null);
        payload.put("storeId", product.getStoreId());
        payload.put("storeName", store != null ? store.getName() : "Platform Store");
        payload.put("price", product.getPrice());
        payload.put("taxRatePercent", product.getTaxRatePercent());
        payload.put("taxInclusive", product.isTaxInclusive());
        payload.put("stockQuantity", product.getStockQuantity());
        payload.put("inStock", product.getStockQuantity() != null && product.getStockQuantity() > 0);
        String rawImages = FileStorageService.toAbsoluteUrl(product.getImageUrls());
        String primaryImage = FileStorageService.firstImageUrl(rawImages);
        payload.put("imageUrl", primaryImage);
        payload.put("imageUrls", rawImages);
        payload.put("averageRating", average);
        payload.put("reviewCount", reviews.size());
        payload.put("createdAt", product.getCreatedAt());
        if (includeReviews) {
            payload.put("reviews", reviews.stream().map(review -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", review.getId());
                item.put("userId", review.getUser().getId());
                item.put("reviewerName", review.getUser().getFullName());
                item.put("rating", review.getRating());
                item.put("comment", review.getComment() == null ? "" : review.getComment());
                item.put("createdAt", review.getCreatedAt());
                return item;
            }).toList());
        }
        return payload;
    }
}
