package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Product;
import com.pos.entity.StockTransfer;
import com.pos.exception.BadRequestException;
import com.pos.repository.StockTransferRepository;
import com.pos.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockTransferControllerTest {

    @Mock private StockTransferRepository transferRepository;
    @Mock private ProductService productService;

    @InjectMocks
    private StockTransferController controller;

    @Test
    void createAndTransitionTransferWorkflow() {
        Product p = new Product();
        p.setId(1L);
        when(productService.getProductEntity(1L)).thenReturn(p);
        when(transferRepository.save(any(StockTransfer.class))).thenAnswer(inv -> {
            StockTransfer st = inv.getArgument(0);
            ReflectionTestUtils.setField(st, "id", 1L);
            ReflectionTestUtils.setField(st, "createdAt", Instant.now());
            return st;
        });

        var created = controller.create(new StockTransferController.TransferRequest(
                1L, 2L, "Rebalance", List.of(new StockTransferController.TransferItemInput(1L, 5))
        ));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).containsEntry("status", "REQUESTED");

        StockTransfer existing = new StockTransfer();
        ReflectionTestUtils.setField(existing, "id", 1L);
        ReflectionTestUtils.setField(existing, "createdAt", Instant.now());
        existing.setTransferNumber("TRF-1");
        existing.setFromStoreId(1L);
        existing.setToStoreId(2L);
        when(transferRepository.findById(1L)).thenReturn(Optional.of(existing));

        assertThat(controller.approve(1L)).containsEntry("status", "APPROVED");
        assertThat(controller.dispatch(1L)).containsEntry("status", "DISPATCHED");
        assertThat(controller.receive(1L)).containsEntry("status", "RECEIVED");
    }

    @Test
    void createRejectsSameSourceAndDestinationStore() {
        assertThatThrownBy(() -> controller.create(new StockTransferController.TransferRequest(
                1L, 1L, null, List.of(new StockTransferController.TransferItemInput(1L, 1))
        ))).isInstanceOf(BadRequestException.class);
    }
}
