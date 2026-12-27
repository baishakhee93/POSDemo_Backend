package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.OrderDtos.CreateOrderItemRequest;
import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.*;
import com.pos.repository.*;
import com.pos.service.OrderService;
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
class SyncControllerTest {

    @Mock private ProductRepository productRepository;
    @Mock private ProductService productService;
    @Mock private CategoryRepository categoryRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private TaxRateRepository taxRateRepository;
    @Mock private DiscountRuleRepository discountRepository;
    @Mock private PosOrderRepository orderRepository;
    @Mock private SyncConflictRepository conflictRepository;
    @Mock private SyncCheckpointRepository checkpointRepository;
    @Mock private OrderService orderService;

    @InjectMocks
    private SyncController controller;

    @Test
    void pushHandlesIdempotentCashAndFlagsOfflineOnlinePaymentConflict() {
        OrderResponse created = new OrderResponse(
                10L, "POS-10", null, null, "Cashier", OrderStatus.COMPLETED, PaymentMethod.CASH,
                BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN,
                BigDecimal.TEN, BigDecimal.ZERO, null, List.of(), Instant.now(), null
        );
        when(orderRepository.findByClientOrderId("off-1")).thenReturn(Optional.empty());
        when(orderRepository.findByClientOrderId("off-2")).thenReturn(Optional.empty());
        when(orderService.createOrder(any())).thenReturn(created);
        when(orderRepository.findById(10L)).thenReturn(Optional.of(new PosOrder()));
        when(conflictRepository.save(any(SyncConflict.class))).thenAnswer(inv -> {
            SyncConflict sc = inv.getArgument(0);
            ReflectionTestUtils.setField(sc, "id", 99L);
            return sc;
        });
        when(checkpointRepository.findByDeviceId(1L)).thenReturn(Optional.empty());

        var cashPayload = new SyncController.OfflineSalePayload("off-1",
                new CreateOrderRequest(null, "Cashier", PaymentMethod.CASH, null, BigDecimal.TEN, null,
                        List.of(new CreateOrderItemRequest(1L, 1, null))));
        var onlinePayload = new SyncController.OfflineSalePayload("off-2",
                new CreateOrderRequest(null, "Cashier", PaymentMethod.UPI, null, BigDecimal.TEN, null,
                        List.of(new CreateOrderItemRequest(1L, 1, null))));

        var res = controller.push(new SyncController.SyncPushRequest(1L, List.of(cashPayload, onlinePayload)));

        List<?> ack = (List<?>) res.get("acknowledged");
        List<?> conflicts = (List<?>) res.get("conflicts");
        assertThat(ack).hasSize(1);
        assertThat(conflicts).hasSize(1);
        verify(checkpointRepository).save(any(SyncCheckpoint.class));
    }
}
