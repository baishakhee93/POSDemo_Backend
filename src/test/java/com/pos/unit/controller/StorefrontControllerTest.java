package com.pos.unit.controller;

import com.pos.controller.StorefrontController;
import com.pos.dto.CategoryDtos.CategoryResponse;
import com.pos.entity.Brand;
import com.pos.entity.Category;
import com.pos.entity.Product;
import com.pos.entity.Store;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.BrandRepository;
import com.pos.repository.CategoryRepository;
import com.pos.repository.ProductRepository;
import com.pos.repository.ProductReviewRepository;
import com.pos.repository.StoreRepository;
import com.pos.service.CategoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StorefrontControllerTest {

    @Mock private ProductRepository productRepository;
    @Mock private ProductReviewRepository reviewRepository;
    @Mock private CategoryService categoryService;
    @Mock private CategoryRepository categoryRepository;
    @Mock private BrandRepository brandRepository;
    @Mock private StoreRepository storeRepository;

    @InjectMocks
    private StorefrontController controller;

    @Test
    void listsStorefrontCatalogCategoriesBrandsAndHidesInactiveProducts() {
        Product active = new Product();
        active.setId(10L);
        active.setName("Granola");
        active.setSku("GRN-1");
        active.setPrice(new BigDecimal("149.00"));
        active.setStockQuantity(20);
        active.setStoreId(2L);
        active.setActive(true);

        Store activeStore = new Store();
        activeStore.setId(2L);
        activeStore.setName("Approved Vendor");
        activeStore.setStatus("ACTIVE");

        when(productRepository.searchStorefrontProducts(eq("Granola"), eq(null), eq(null), any()))
                .thenReturn(new PageImpl<>(List.of(active)));
        when(reviewRepository.findAllByProductIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());
        when(storeRepository.findById(2L)).thenReturn(Optional.of(activeStore));

        Page<Map<String, Object>> page = controller.search("Granola", null, null, null, PageRequest.of(0, 10));
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getContent().get(0)).containsEntry("storeName", "Approved Vendor");

        when(productRepository.findById(10L)).thenReturn(Optional.of(active));
        Map<String, Object> detail = controller.productDetail(10L);
        assertThat(detail).containsEntry("reviewCount", 0);

        active.setActive(false);
        assertThatThrownBy(() -> controller.productDetail(10L))
                .isInstanceOf(ResourceNotFoundException.class);

        when(categoryService.findAll()).thenReturn(List.of(new CategoryResponse(1L, "Snacks", "Snacks", Instant.now())));
        assertThat(controller.categories()).hasSize(1);

        Category root = new Category();
        root.setId(1L);
        root.setName("Snacks");
        when(categoryRepository.findAll()).thenReturn(List.of(root));
        assertThat(controller.categoryTree()).hasSize(1);

        Brand activeBrand = new Brand();
        activeBrand.setId(1L);
        activeBrand.setName("FreshCo");
        activeBrand.setActive(true);
        Brand inactiveBrand = new Brand();
        inactiveBrand.setId(2L);
        inactiveBrand.setName("OldCo");
        inactiveBrand.setActive(false);
        when(brandRepository.findAll()).thenReturn(List.of(activeBrand, inactiveBrand));
        assertThat(controller.brands()).hasSize(1);
    }
}
