package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.ProductDtos.ProductRequest;
import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.entity.Product;
import com.pos.entity.ProductBarcode;
import com.pos.entity.ProductPriceHistory;
import com.pos.entity.ProductVariant;
import com.pos.repository.*;
import com.pos.service.AuditLogService;
import com.pos.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductControllerTest {

    @Mock private ProductService productService;
    @Mock private ProductRepository productRepository;
    @Mock private ProductVariantRepository variantRepository;
    @Mock private ProductBarcodeRepository barcodeRepository;
    @Mock private ProductPriceHistoryRepository priceHistoryRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private ProductController controller;

    @Test
    void barcodePriceUpdateVariantAndExportWork() {
        Product product = new Product();
        product.setId(1L);
        product.setName("Espresso");
        product.setSku("BEV-001");
        product.setPrice(new BigDecimal("3.50"));
        product.setCostPrice(new BigDecimal("1.20"));
        product.setTaxRatePercent(new BigDecimal("5.00"));
        product.setStockQuantity(50);

        ProductResponse sampleResp = new ProductResponse(
                1L, "Espresso", "BEV-001", "8901", null, 1L, "Beverages",
                new BigDecimal("3.95"), new BigDecimal("1.20"), new BigDecimal("5.00"),
                50, 10, false, true, Instant.now(), Instant.now()
        );

        ProductBarcode pb = new ProductBarcode();
        pb.setProduct(product);
        pb.setBarcode("8901");
        when(barcodeRepository.findByBarcode("8901")).thenReturn(Optional.of(pb));
        when(productService.toResponse(product)).thenReturn(sampleResp);
        assertThat(controller.getByBarcode("8901").sku()).isEqualTo("BEV-001");

        when(productService.getProductEntity(1L)).thenReturn(product);
        when(productRepository.save(product)).thenReturn(product);
        ProductResponse priceRes = controller.updatePrice(1L, new ProductController.UpdatePriceRequest(new BigDecimal("3.95"), "New price"));
        assertThat(priceRes.price()).isEqualByComparingTo("3.95");
        verify(priceHistoryRepository).save(any(ProductPriceHistory.class));

        when(variantRepository.existsBySkuIgnoreCase("BEV-001-L")).thenReturn(false);
        when(variantRepository.save(any(ProductVariant.class))).thenAnswer(inv -> {
            ProductVariant v = inv.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(v, "id", 1L);
            return v;
        });
        var varRes = controller.createVariant(1L, new ProductController.VariantRequest("Large", "BEV-001-L", null, new BigDecimal("4.50"), 10));
        assertThat(varRes.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        when(productRepository.findAll()).thenReturn(List.of(product));
        var csv = controller.exportCsv();
        assertThat(csv.getBody()).contains("BEV-001", "Espresso");
    }

    @Test
    void bulkImportReportsCountsAndErrors() {
        ProductRequest ok = new ProductRequest("A", "SKU-A", null, null, null, BigDecimal.ONE, null, null, 5, null, true);
        ProductRequest dup = new ProductRequest("B", "SKU-B", null, null, null, BigDecimal.ONE, null, null, 5, null, true);

        when(productService.create(ok)).thenReturn(mock(ProductResponse.class));
        when(productService.create(dup)).thenThrow(new RuntimeException("Duplicate"));

        var res = controller.bulkImport(List.of(ok, dup));
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(res.getBody()).containsEntry("importedCount", 1);
        assertThat(res.getBody()).containsEntry("errorCount", 1);
    }
}
