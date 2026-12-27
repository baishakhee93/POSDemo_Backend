package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.dto.OrderDtos.CreateOrderItemRequest;
import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.OrderStatus;
import com.pos.entity.PaymentMethod;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderControllerTest {

    @Mock private OrderService orderService;
    @InjectMocks private OrderController controller;

    @Test
    void createGetByNumberAndRefundDelegateToOrderService() {
        OrderResponse resp = new OrderResponse(
                1L, "POS-1", null, null, "Jane", OrderStatus.COMPLETED, PaymentMethod.CASH,
                BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN,
                BigDecimal.TEN, BigDecimal.ZERO, null, List.of(), Instant.now(), null
        );
        when(orderService.createOrder(any())).thenReturn(resp);
        when(orderService.findByOrderNumber("POS-1")).thenReturn(resp);
        when(orderService.refundOrder(1L)).thenReturn(resp);

        var created = controller.create(new CreateOrderRequest(
                null, "Jane", PaymentMethod.CASH, null, BigDecimal.TEN, null,
                List.of(new CreateOrderItemRequest(1L, 1, null))
        ));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(((OrderResponse) controller.getByOrderNumber("POS-1")).orderNumber()).isEqualTo("POS-1");
        assertThat(controller.refund(1L).id()).isEqualTo(1L);
    }
}
