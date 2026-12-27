package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Product;
import com.pos.entity.ProductReturn;
import com.pos.entity.ReturnItem;
import com.pos.entity.StockMovement;
import com.pos.repository.ProductRepository;
import com.pos.repository.ProductReturnRepository;
import com.pos.repository.StockMovementRepository;
import com.pos.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReturnControllerTest {

    @Mock private ProductReturnRepository returnRepository;
    @Mock private ProductService productService;
    @Mock private ProductRepository productRepository;
    @Mock private StockMovementRepository movementRepository;

    @InjectMocks
    private ReturnController controller;

    @Test
    void approveAndRestockReturnedItems() {
        Product p = new Product();
        p.setId(1L);
        p.setStockQuantity(10);

        ProductReturn pr = new ProductReturn();
        ReflectionTestUtils.setField(pr, "id", 1L);
        ReflectionTestUtils.setField(pr, "createdAt", Instant.now());
        pr.setReturnNumber("RET-1");
        pr.setOrderId(1L);
        pr.setRefundAmount(new BigDecimal("5.00"));
        ReturnItem ri = new ReturnItem();
        ri.setProductReturn(pr);
        ri.setProductId(1L);
        ri.setQuantity(2);
        pr.getItems().add(ri);

        when(returnRepository.findById(1L)).thenReturn(Optional.of(pr));
        when(returnRepository.save(any(ProductReturn.class))).thenAnswer(inv -> inv.getArgument(0));
        when(productService.getProductEntity(1L)).thenReturn(p);

        assertThat(controller.approve(1L)).containsEntry("status", "APPROVED");
        assertThat(controller.restock(1L)).containsEntry("status", "RESTOCKED");
        assertThat(p.getStockQuantity()).isEqualTo(12);
        verify(movementRepository).save(any(StockMovement.class));
    }
}
