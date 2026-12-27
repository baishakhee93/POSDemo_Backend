package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.ProductDtos.ProductResponse;
import com.pos.entity.Product;
import com.pos.entity.StockCount;
import com.pos.entity.StockCountItem;
import com.pos.entity.StockMovement;
import com.pos.repository.ProductRepository;
import com.pos.repository.StockCountRepository;
import com.pos.repository.StockMovementRepository;
import com.pos.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryControllerTest {

    @Mock private ProductRepository productRepository;
    @Mock private ProductService productService;
    @Mock private StockMovementRepository movementRepository;
    @Mock private StockCountRepository stockCountRepository;

    @InjectMocks
    private InventoryController controller;

    @Test
    void stockInAndValuationAndStockCountCompleteWork() {
        Product p = new Product();
        p.setId(1L);
        p.setName("Milk");
        p.setSku("M-1");
        p.setPrice(new BigDecimal("10.00"));
        p.setCostPrice(new BigDecimal("6.00"));
        p.setStockQuantity(10);
        p.setActive(true);

        when(productService.getProductEntity(1L)).thenReturn(p);
        when(productRepository.save(any(Product.class))).thenReturn(p);
        when(productService.toResponse(p)).thenReturn(mock(ProductResponse.class));

        controller.stockIn(new InventoryController.StockChangeRequest(1L, 1L, 5, "IN-1", "Restock"));
        assertThat(p.getStockQuantity()).isEqualTo(15);
        verify(movementRepository).save(any(StockMovement.class));

        when(productRepository.findAll()).thenReturn(List.of(p));
        var val = controller.valuation();
        assertThat((BigDecimal) val.get("totalCostValue")).isEqualByComparingTo("90.00");
        assertThat((BigDecimal) val.get("totalRetailValue")).isEqualByComparingTo("150.00");

        when(stockCountRepository.save(any(StockCount.class))).thenAnswer(inv -> {
            StockCount sc = inv.getArgument(0);
            ReflectionTestUtils.setField(sc, "id", 1L);
            ReflectionTestUtils.setField(sc, "startedAt", java.time.Instant.now());
            return sc;
        });
        var countRes = controller.startCount(new InventoryController.StartCountRequest(
                1L, "Check", List.of(new InventoryController.StockCountItemInput(1L, 12))
        ));
        assertThat(countRes.getStatusCode().value()).isEqualTo(201);

        StockCount sc = new StockCount();
        ReflectionTestUtils.setField(sc, "id", 1L);
        ReflectionTestUtils.setField(sc, "startedAt", java.time.Instant.now());
        StockCountItem sci = new StockCountItem();
        sci.setStockCount(sc);
        sci.setProduct(p);
        sci.setExpectedQuantity(15);
        sci.setCountedQuantity(12);
        sc.getItems().add(sci);
        when(stockCountRepository.findById(1L)).thenReturn(Optional.of(sc));

        var completed = controller.completeCount(1L);
        assertThat(completed).containsEntry("status", "COMPLETED");
        assertThat(p.getStockQuantity()).isEqualTo(12);
    }
}
