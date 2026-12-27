package com.pos.controller;

import com.pos.dto.ProductDtos.ProductPatchRequest;
import com.pos.dto.ProductDtos.ProductRequest;
import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.dto.ProductDtos.ProductStatusRequest;
import com.pos.dto.ProductDtos.StockAdjustmentRequest;
import com.pos.entity.*;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.*;
import com.pos.service.AuditLogService;
import com.pos.service.FileStorageService;
import com.pos.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Products", description = "Product catalog, barcodes, variants, bulk import/export, and price history")
public class ProductController {

    private final ProductService productService;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductBarcodeRepository barcodeRepository;
    private final ProductPriceHistoryRepository priceHistoryRepository;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private FileStorageService fileStorageService;

    public record UpdatePriceRequest(@NotNull @DecimalMin("0.00") BigDecimal price, String reason) {}
    public record AssignBarcodeRequest(@NotBlank String barcode, String format, Boolean primary) {}
    public record VariantRequest(@NotBlank String variantName, @NotBlank String sku, String barcode,
                                 @NotNull @DecimalMin("0.00") BigDecimal price, Integer stockQuantity) {}
    public record ImageUploadRequest(@NotBlank String imageUrl) {}

    public ProductController(
            ProductService productService,
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            ProductBarcodeRepository barcodeRepository,
            ProductPriceHistoryRepository priceHistoryRepository,
            AuditLogService auditLogService
    ) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.barcodeRepository = barcodeRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @Operation(summary = "Product listing")
    public Page<ProductResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long vendorId,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        return productService.search(search, categoryId, active, storeId, vendorId, pageable);
    }

    @GetMapping("/search")
    @Operation(summary = "Search products")
    public Page<ProductResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long vendorId,
            @PageableDefault(size = 20, sort = "name") Pageable pageable
    ) {
        String term = q != null ? q : search;
        return productService.search(term, categoryId, active, storeId, vendorId, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Product details")
    public ProductResponse getById(@PathVariable Long id) {
        return productService.findById(id);
    }

    @GetMapping("/barcode/{code}")
    @Transactional(readOnly = true)
    @Operation(summary = "Scan barcode")
    public ProductResponse getByBarcode(@PathVariable String code) {
        Optional<ProductBarcode> extra = barcodeRepository.findByBarcode(code.trim());
        if (extra.isPresent()) {
            productService.ensureAccessibleByCurrentActor(extra.get().getProduct());
            return productService.toResponse(extra.get().getProduct());
        }
        return productService.findByBarcode(code);
    }

    @GetMapping("/sku/{sku}")
    @Transactional(readOnly = true)
    @Operation(summary = "Search by SKU")
    public ProductResponse getBySku(@PathVariable String sku) {
        Product p = productRepository.findBySkuIgnoreCase(sku.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Product not found for SKU: " + sku));
        productService.ensureAccessibleByCurrentActor(p);
        return productService.toResponse(p);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Add product (supports optional empty or URL imageUrl)")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.create(request));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Add product via multipart/form-data with optional file upload or image URL")
    public ResponseEntity<ProductResponse> createMultipart(
            @RequestParam String name,
            @RequestParam String sku,
            @RequestParam(required = false) String barcode,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long brandId,
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long vendorId,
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
        String resolvedImage = resolveUploadedOrLinkImage(file, image, imageUrl, imageLink, imageUrls);
        ProductRequest req = new ProductRequest(
                name, sku, barcode, description, categoryId, price, costPrice, taxRatePercent,
                stockQuantity, lowStockThreshold, active, resolvedImage, brandId, hsnCode, taxInclusive, storeId, vendorId
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.create(req));
    }

    private String resolveUploadedOrLinkImage(MultipartFile file, MultipartFile image, String... links) throws IOException {
        boolean hasFile = (file != null && !file.isEmpty()) || (image != null && !image.isEmpty());
        if (hasFile && fileStorageService != null) {
            return fileStorageService.storeImage(file, image, auditLogService.getCurrentUserOrNull());
        }
        for (String link : links) {
            if (link != null && !link.isBlank()) {
                return link.trim();
            }
        }
        return null;
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update product")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Partially update product")
    public ProductResponse patch(@PathVariable Long id, @Valid @RequestBody ProductPatchRequest request) {
        return productService.patch(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Activate or deactivate product")
    public ProductResponse toggleStatus(@PathVariable Long id, @Valid @RequestBody ProductStatusRequest request) {
        return productService.updateStatus(id, request.active());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Archive product")
    public void archive(@PathVariable Long id) {
        productService.deactivate(id);
    }

    @PatchMapping("/{id}/stock")
    @Operation(summary = "Adjust product stock quantity")
    public ProductResponse adjustStock(@PathVariable Long id, @Valid @RequestBody StockAdjustmentRequest request) {
        return productService.adjustStock(id, request);
    }

    @PostMapping("/bulk-import")
    @Operation(summary = "Bulk product import")
    public ResponseEntity<Map<String, Object>> bulkImport(@Valid @RequestBody List<ProductRequest> requests) {
        List<ProductResponse> created = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (ProductRequest req : requests) {
            try {
                created.add(productService.create(req));
            } catch (Exception ex) {
                errors.add(req.sku() + ": " + ex.getMessage());
            }
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("importedCount", created.size(), "errorCount", errors.size(), "errors", errors, "products", created));
    }

    @GetMapping("/export")
    @Transactional(readOnly = true)
    @Operation(summary = "Export products as CSV")
    public ResponseEntity<String> exportCsv() {
        Long vendorStoreId = productService.resolveVendorStoreIdIfVendor().orElse(null);
        StringBuilder sb = new StringBuilder("id,sku,barcode,name,price,costPrice,taxRatePercent,stockQuantity,active\n");
        for (Product p : productRepository.findAll()) {
            if (p.isDeleted() || (vendorStoreId != null && !vendorStoreId.equals(p.getStoreId()))) {
                continue;
            }
            sb.append(p.getId()).append(',')
                    .append(escapeCsv(p.getSku())).append(',')
                    .append(escapeCsv(p.getBarcode())).append(',')
                    .append(escapeCsv(p.getName())).append(',')
                    .append(p.getPrice()).append(',')
                    .append(p.getCostPrice()).append(',')
                    .append(p.getTaxRatePercent()).append(',')
                    .append(p.getStockQuantity()).append(',')
                    .append(p.isActive()).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=products.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(sb.toString());
    }

    @PutMapping("/{id}/price")
    @Operation(summary = "Update price and record price history")
    public ProductResponse updatePrice(@PathVariable Long id, @Valid @RequestBody UpdatePriceRequest req) {
        Product p = productService.getProductEntity(id);
        ProductPriceHistory history = new ProductPriceHistory();
        history.setProduct(p);
        history.setOldPrice(p.getPrice());
        history.setNewPrice(req.price());
        UserAccount current = auditLogService.getCurrentUserOrNull();
        history.setChangedBy(current != null ? current.getEmail() : "system");
        history.setReason(req.reason());
        priceHistoryRepository.save(history);

        p.setPrice(req.price());
        return productService.toResponse(productRepository.save(p));
    }

    @PostMapping(value = "/{id}/images", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Attach image URL to product")
    public ProductResponse addImage(@PathVariable Long id, @Valid @RequestBody ImageUploadRequest req) {
        Product p = productService.getProductEntity(id);
        String existing = p.getImageUrls();
        String url = FileStorageService.toAbsoluteUrl(req.imageUrl());
        p.setImageUrls(existing == null || existing.isBlank() ? url : existing + "," + url);
        return productService.toResponse(productRepository.save(p));
    }

    @PostMapping(value = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload image file to product")
    public ProductResponse uploadProductImageFile(
            @PathVariable Long id,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        if (fileStorageService == null) {
            throw new IllegalStateException("File storage service is not configured");
        }
        Product p = productService.getProductEntity(id);
        String url = fileStorageService.storeImage(file, image, auditLogService.getCurrentUserOrNull());
        String existing = p.getImageUrls();
        p.setImageUrls(existing == null || existing.isBlank() ? url : existing + "," + url);
        return productService.toResponse(productRepository.save(p));
    }

    @GetMapping("/{id}/variants")
    @Transactional(readOnly = true)
    @Operation(summary = "Get product variants")
    public List<Map<String, Object>> getVariants(@PathVariable Long id) {
        productService.getProductEntity(id);
        return variantRepository.findAllByProductId(id).stream().map(this::toVariantDto).toList();
    }

    @PostMapping("/{id}/variants")
    @Operation(summary = "Create product variant")
    public ResponseEntity<Map<String, Object>> createVariant(@PathVariable Long id, @Valid @RequestBody VariantRequest req) {
        Product product = productService.getProductEntity(id);
        if (variantRepository.existsBySkuIgnoreCase(req.sku().trim())) {
            throw new ConflictException("Variant SKU already exists: " + req.sku());
        }
        ProductVariant variant = new ProductVariant();
        variant.setProduct(product);
        variant.setVariantName(req.variantName().trim());
        variant.setSku(req.sku().trim());
        variant.setBarcode(req.barcode());
        variant.setPrice(req.price());
        variant.setStockQuantity(req.stockQuantity() != null ? req.stockQuantity() : 0);
        return ResponseEntity.status(HttpStatus.CREATED).body(toVariantDto(variantRepository.save(variant)));
    }

    @PostMapping("/{id}/barcodes")
    @Operation(summary = "Assign additional barcode to product")
    public ResponseEntity<Map<String, Object>> assignBarcode(@PathVariable Long id, @Valid @RequestBody AssignBarcodeRequest req) {
        Product product = productService.getProductEntity(id);
        String code = req.barcode().trim();
        if (barcodeRepository.existsByBarcode(code)) {
            throw new ConflictException("Barcode already assigned: " + code);
        }
        ProductBarcode pb = new ProductBarcode();
        pb.setProduct(product);
        pb.setBarcode(code);
        pb.setFormat(req.format() != null ? req.format() : "EAN13");
        pb.setPrimaryBarcode(Boolean.TRUE.equals(req.primary()));
        if (Boolean.TRUE.equals(req.primary())) {
            product.setBarcode(code);
            productRepository.save(product);
        }
        ProductBarcode saved = barcodeRepository.save(pb);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "id", saved.getId(),
                "productId", product.getId(),
                "barcode", saved.getBarcode(),
                "format", saved.getFormat(),
                "primaryBarcode", saved.isPrimaryBarcode()
        ));
    }

    @GetMapping("/{id}/price-history")
    @Transactional(readOnly = true)
    @Operation(summary = "Get product price history")
    public List<Map<String, Object>> priceHistory(@PathVariable Long id) {
        productService.getProductEntity(id);
        return priceHistoryRepository.findAllByProductIdOrderByChangedAtDesc(id).stream()
                .map(h -> Map.<String, Object>of(
                        "id", h.getId(),
                        "oldPrice", h.getOldPrice(),
                        "newPrice", h.getNewPrice(),
                        "changedBy", h.getChangedBy() != null ? h.getChangedBy() : "",
                        "reason", h.getReason() != null ? h.getReason() : "",
                        "changedAt", h.getChangedAt()
                ))
                .toList();
    }

    private Map<String, Object> toVariantDto(ProductVariant v) {
        return Map.of(
                "id", v.getId(),
                "productId", v.getProduct().getId(),
                "variantName", v.getVariantName(),
                "sku", v.getSku(),
                "barcode", v.getBarcode() != null ? v.getBarcode() : "",
                "price", v.getPrice(),
                "stockQuantity", v.getStockQuantity()
        );
    }

    private String escapeCsv(String v) {
        if (v == null) return "";
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
