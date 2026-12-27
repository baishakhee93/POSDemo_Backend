package com.pos.repository;

import com.pos.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByBarcode(String barcode);

    Optional<Product> findBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsByBarcode(String barcode);

    boolean existsByCategoryId(Long categoryId);
    List<Product> findAllByStoreIdOrderByNameAsc(Long storeId);
    List<Product> findAllByStoreIdAndDeletedFalseOrderByNameAsc(Long storeId);
    List<Product> findAllByStoreIdAndActiveTrueOrderByNameAsc(Long storeId);

    @Query("""
        SELECT p FROM Product p
        LEFT JOIN p.category c
        WHERE p.deleted = false
          AND (:active IS NULL OR p.active = :active)
          AND (:categoryId IS NULL OR c.id = :categoryId)
          AND (
            :search IS NULL
            OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(COALESCE(p.barcode, '')) LIKE LOWER(CONCAT('%', :search, '%'))
          )
        """)
    Page<Product> searchProducts(
            @Param("search") String search,
            @Param("categoryId") Long categoryId,
            @Param("active") Boolean active,
            Pageable pageable);

    @Query("""
        SELECT p FROM Product p
        LEFT JOIN p.category c
        WHERE p.deleted = false
          AND p.storeId = :storeId
          AND (:active IS NULL OR p.active = :active)
          AND (:categoryId IS NULL OR c.id = :categoryId)
          AND (
            :search IS NULL
            OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(COALESCE(p.barcode, '')) LIKE LOWER(CONCAT('%', :search, '%'))
          )
        """)
    Page<Product> searchProductsByStore(
            @Param("storeId") Long storeId,
            @Param("search") String search,
            @Param("categoryId") Long categoryId,
            @Param("active") Boolean active,
            Pageable pageable);

    @Query("SELECT p FROM Product p WHERE p.active = true AND p.stockQuantity <= p.lowStockThreshold ORDER BY p.stockQuantity ASC")
    List<Product> findLowStockProducts();

    @Query("SELECT p FROM Product p WHERE p.active = true AND p.stockQuantity <= 0 ORDER BY p.name ASC")
    List<Product> findOutOfStockProducts();

    @Query("SELECT p FROM Product p WHERE p.active = true AND p.expiryDate IS NOT NULL AND p.expiryDate <= :cutoff ORDER BY p.expiryDate ASC")
    List<Product> findExpiringProducts(@Param("cutoff") LocalDate cutoff);

    @Query("""
        SELECT p FROM Product p
        LEFT JOIN p.category c
        LEFT JOIN p.brand b
        WHERE p.active = true
          AND p.deleted = false
          AND (p.storeId IS NULL OR p.storeId IN (SELECT s.id FROM Store s WHERE UPPER(s.status) IN ('ACTIVE', 'APPROVED')))
          AND (:categoryId IS NULL OR c.id = :categoryId)
          AND (:brandId IS NULL OR b.id = :brandId)
          AND (
            :search IS NULL
            OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(COALESCE(p.description, '')) LIKE LOWER(CONCAT('%', :search, '%'))
            OR LOWER(COALESCE(p.barcode, '')) LIKE LOWER(CONCAT('%', :search, '%'))
          )
        """)
    Page<Product> searchStorefrontProducts(
            @Param("search") String search,
            @Param("categoryId") Long categoryId,
            @Param("brandId") Long brandId,
            Pageable pageable);
}
