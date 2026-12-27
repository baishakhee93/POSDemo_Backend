package com.pos.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;

public final class ProductDtos {

    private ProductDtos() {}

    public record ProductRequest(
            @NotBlank(message = "Product name is required")
            @Size(max = 150)
            String name,

            @NotBlank(message = "SKU is required")
            @Size(max = 64)
            String sku,

            @Size(max = 64)
            String barcode,

            @Size(max = 1000)
            String description,

            @com.fasterxml.jackson.annotation.JsonAlias({"category", "category_id"})
            Long categoryId,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.00", inclusive = true, message = "Price cannot be negative")
            BigDecimal price,

            @DecimalMin(value = "0.00", inclusive = true, message = "Cost price cannot be negative")
            BigDecimal costPrice,

            @DecimalMin(value = "0.00", inclusive = true)
            @DecimalMax(value = "100.00", inclusive = true)
            BigDecimal taxRatePercent,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            @com.fasterxml.jackson.annotation.JsonAlias({"stock", "quantity"})
            Integer stockQuantity,

            @Min(value = 0, message = "Low stock threshold cannot be negative")
            Integer lowStockThreshold,

            Boolean active,

            @Size(max = 1000)
            @com.fasterxml.jackson.annotation.JsonAlias({"imageUrl", "image", "imageLink"})
            String imageUrls,

            @com.fasterxml.jackson.annotation.JsonAlias({"brand", "brand_id"})
            Long brandId,

            @Size(max = 20)
            String hsnCode,

            Boolean taxInclusive,

            Long storeId,

            Long vendorId
    ) {
        public ProductRequest(
                String name,
                String sku,
                String barcode,
                String description,
                Long categoryId,
                BigDecimal price,
                BigDecimal costPrice,
                BigDecimal taxRatePercent,
                Integer stockQuantity,
                Integer lowStockThreshold,
                Boolean active
        ) {
            this(name, sku, barcode, description, categoryId, price, costPrice, taxRatePercent,
                    stockQuantity, lowStockThreshold, active, null, null, null, null, null, null);
        }
    }

    public record ProductPatchRequest(
            @Size(max = 150) String name,
            @Size(max = 64) String sku,
            @Size(max = 64) String barcode,
            @Size(max = 1000) String description,
            @com.fasterxml.jackson.annotation.JsonAlias({"category", "category_id"}) Long categoryId,
            @DecimalMin(value = "0.00", inclusive = true, message = "Price cannot be negative") BigDecimal price,
            @DecimalMin(value = "0.00", inclusive = true, message = "Cost price cannot be negative") BigDecimal costPrice,
            @DecimalMin(value = "0.00", inclusive = true) @DecimalMax(value = "100.00", inclusive = true) BigDecimal taxRatePercent,
            @Min(value = 0, message = "Stock quantity cannot be negative")
            @com.fasterxml.jackson.annotation.JsonAlias({"stock", "quantity"}) Integer stockQuantity,
            @Min(value = 0, message = "Low stock threshold cannot be negative") Integer lowStockThreshold,
            Boolean active,
            @Size(max = 1000) @com.fasterxml.jackson.annotation.JsonAlias({"imageUrl", "image"}) String imageUrls,
            @com.fasterxml.jackson.annotation.JsonAlias({"brand", "brand_id"}) Long brandId,
            @Size(max = 20) String hsnCode,
            Boolean taxInclusive
    ) {}

    public record ProductStatusRequest(@NotNull Boolean active) {}

    public record StockAdjustmentRequest(
            @NotNull(message = "Quantity delta is required")
            Integer delta,
            String reason
    ) {}

    public record ProductResponse(
            Long id,
            String name,
            String sku,
            String barcode,
            String description,
            Long categoryId,
            String categoryName,
            Long brandId,
            String brandName,
            BigDecimal price,
            BigDecimal costPrice,
            BigDecimal taxRatePercent,
            Integer stockQuantity,
            Integer lowStockThreshold,
            boolean lowStock,
            boolean active,
            Instant createdAt,
            Instant updatedAt,
            Long storeId,
            String storeName,
            Long vendorId,
            String vendorName,
            String imageUrls
    ) {
        public String getImageUrl() {
            if (imageUrls == null || imageUrls.isBlank()) {
                return null;
            }
            for (String part : imageUrls.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) {
                    return trimmed;
                }
            }
            return null;
        }
        public ProductResponse(
                Long id,
                String name,
                String sku,
                String barcode,
                String description,
                Long categoryId,
                String categoryName,
                BigDecimal price,
                BigDecimal costPrice,
                BigDecimal taxRatePercent,
                Integer stockQuantity,
                Integer lowStockThreshold,
                boolean lowStock,
                boolean active,
                Instant createdAt,
                Instant updatedAt
        ) {
            this(id, name, sku, barcode, description, categoryId, categoryName, null, null, price, costPrice,
                    taxRatePercent, stockQuantity, lowStockThreshold, lowStock, active, createdAt, updatedAt,
                    null, null, null, null, null);
        }

        public ProductResponse(
                Long id,
                String name,
                String sku,
                String barcode,
                String description,
                Long categoryId,
                String categoryName,
                BigDecimal price,
                BigDecimal costPrice,
                BigDecimal taxRatePercent,
                Integer stockQuantity,
                Integer lowStockThreshold,
                boolean lowStock,
                boolean active,
                Instant createdAt,
                Instant updatedAt,
                Long storeId,
                String imageUrls
        ) {
            this(id, name, sku, barcode, description, categoryId, categoryName, null, null, price, costPrice,
                    taxRatePercent, stockQuantity, lowStockThreshold, lowStock, active, createdAt, updatedAt,
                    storeId, null, null, null, imageUrls);
        }
    }
}
