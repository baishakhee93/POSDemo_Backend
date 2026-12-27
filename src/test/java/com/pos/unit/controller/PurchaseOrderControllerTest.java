package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.*;
import com.pos.repository.*;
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
class PurchaseOrderControllerTest {

    @Mock private PurchaseOrderRepository poRepository;
    @Mock private SupplierRepository supplierRepository;
    @Mock private ProductService productService;
    @Mock private ProductRepository productRepository;
    @Mock private GoodsReceiptRepository goodsReceiptRepository;
    @Mock private StockMovementRepository movementRepository;

    @InjectMocks
    private PurchaseOrderController controller;

    @Test
    void receiveGoodsPartialUpdatesStockAndStatus() {
        Supplier sup = new Supplier();
        ReflectionTestUtils.setField(sup, "id", 1L);
        sup.setName("Metro");
        Product p = new Product();
        p.setId(1L);
        p.setStockQuantity(10);

        PurchaseOrder po = new PurchaseOrder();
        ReflectionTestUtils.setField(po, "id", 1L);
        ReflectionTestUtils.setField(po, "createdAt", Instant.now());
        po.setPoNumber("PO-123");
        po.setSupplier(sup);
        po.setStatus("APPROVED");
        PurchaseOrderItem item = new PurchaseOrderItem();
        item.setPurchaseOrder(po);
        item.setProduct(p);
        item.setOrderedQuantity(10);
        item.setReceivedQuantity(0);
        item.setUnitCost(BigDecimal.ONE);
        po.getItems().add(item);

        when(poRepository.findById(1L)).thenReturn(Optional.of(po));
        when(poRepository.save(any(PurchaseOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        var partial = controller.receive(1L, new PurchaseOrderController.ReceiveGoodsRequest(
                "Batch 1", List.of(new PurchaseOrderController.ReceiveItemInput(1L, 4))
        ));
        assertThat(partial).containsEntry("status", "PARTIAL_RECEIVED");
        assertThat(p.getStockQuantity()).isEqualTo(14);
        verify(goodsReceiptRepository).save(any(GoodsReceipt.class));
        verify(movementRepository).save(any(StockMovement.class));
    }
}
