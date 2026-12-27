package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.OrderDtos.CreateOrderItemRequest;
import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.*;
import com.pos.repository.PaymentTransactionRepository;
import com.pos.repository.PosOrderRepository;
import com.pos.service.AuditLogService;
import com.pos.service.OrderService;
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
class SalesControllerTest {

    @Mock private OrderService orderService;
    @Mock private PosOrderRepository orderRepository;
    @Mock private PaymentTransactionRepository paymentRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private SalesController controller;

    @Test
    void createSaleRecordsPaymentAndAuditAndVoidRestoresStock() {
        OrderResponse orderResp = new OrderResponse(
                1L, "POS-100", 1L, "Alex", "Jane", OrderStatus.COMPLETED, PaymentMethod.CASH,
                new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("1.00"), new BigDecimal("11.00"),
                new BigDecimal("20.00"), new BigDecimal("9.00"), null, List.of(), Instant.now(), null
        );
        when(orderService.createOrder(any())).thenReturn(orderResp);

        var created = controller.createSale(new CreateOrderRequest(
                1L, "Jane", PaymentMethod.CASH, null, new BigDecimal("20.00"), null,
                List.of(new CreateOrderItemRequest(1L, 1, null))
        ));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        verify(paymentRepository).save(any(PaymentTransaction.class));
        verify(auditLogService).record(eq("CREATE_SALE"), eq("SALE"), eq("1"), isNull(), anyString());

        Product p = new Product();
        p.setStockQuantity(5);
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setQuantity(2);
        PosOrder order = new PosOrder();
        order.setId(1L);
        order.setOrderNumber("POS-100");
        order.setStatus(OrderStatus.COMPLETED);
        order.addItem(item);

        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
        when(orderService.findById(1L)).thenReturn(orderResp);

        controller.voidSale(1L);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.VOIDED);
        assertThat(p.getStockQuantity()).isEqualTo(7);

        var receipt = controller.receipt(1L);
        assertThat(receipt).containsEntry("receiptNumber", "POS-100");
        assertThat(receipt).containsEntry("totalAmount", new BigDecimal("11.00"));
    }
}
