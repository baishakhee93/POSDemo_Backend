package com.pos.unit.service;

import com.pos.service.*;

import com.pos.dto.ProductDtos.ProductRequest;
import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.dto.ProductDtos.StockAdjustmentRequest;
import com.pos.entity.Category;
import com.pos.entity.Product;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock private ProductRepository productRepository;
    @Mock private CategoryService categoryService;

    @InjectMocks
    private ProductService productService;

    @Test
    void createAndAdjustStockWorkCorrectly() {
        Category cat = new Category();
        cat.setId(1L);
        cat.setName("Beverages");
        when(categoryService.getCategoryEntity(1L)).thenReturn(cat);
        when(productRepository.existsBySkuIgnoreCase("BEV-1")).thenReturn(false);
        when(productRepository.existsByBarcode("123456")).thenReturn(false);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> {
            Product p = inv.getArgument(0);
            p.setId(10L);
            return p;
        });

        ProductRequest req = new ProductRequest(
                "Tea", "BEV-1", "123456", "Hot Tea", 1L,
                new BigDecimal("2.00"), new BigDecimal("0.80"), new BigDecimal("5.00"),
                10, 5, true
        );
        ProductResponse res = productService.create(req);
        assertThat(res.id()).isEqualTo(10L);
        assertThat(res.categoryName()).isEqualTo("Beverages");

        Product saved = new Product();
        saved.setId(10L);
        saved.setSku("BEV-1");
        saved.setStockQuantity(10);
        when(productRepository.findById(10L)).thenReturn(Optional.of(saved));

        ProductResponse adjusted = productService.adjustStock(10L, new StockAdjustmentRequest(-3, "Sold"));
        assertThat(adjusted.stockQuantity()).isEqualTo(7);
    }

    @Test
    void createThrowsConflictOnDuplicateSkuAndAdjustRejectsNegativeBalance() {
        when(productRepository.existsBySkuIgnoreCase("DUP-1")).thenReturn(true);
        ProductRequest req = new ProductRequest(
                "Item", "DUP-1", null, null, null,
                BigDecimal.ONE, null, null, 5, null, true
        );
        assertThatThrownBy(() -> productService.create(req)).isInstanceOf(ConflictException.class);

        Product p = new Product();
        p.setId(1L);
        p.setSku("SKU-1");
        p.setStockQuantity(2);
        when(productRepository.findById(1L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> productService.adjustStock(1L, new StockAdjustmentRequest(-5, "Bad")))
                .isInstanceOf(BadRequestException.class);
    }
}
