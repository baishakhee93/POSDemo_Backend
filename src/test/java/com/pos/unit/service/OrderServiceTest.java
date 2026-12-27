package com.pos.unit.service;

import com.pos.service.*;

import com.pos.dto.OrderDtos.CreateOrderItemRequest;
import com.pos.dto.OrderDtos.CreateOrderRequest;
import com.pos.dto.OrderDtos.OrderResponse;
import com.pos.entity.*;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.repository.PosOrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock private PosOrderRepository orderRepository;
    @Mock private ProductService productService;
    @Mock private CustomerService customerService;

    @InjectMocks
    private OrderService orderService;

    @Test
    void createOrderCalculatesTotalsDeductsStockAndAwardsLoyalty() {
        Product p = new Product();
        p.setId(1L);
        p.setName("Coffee");
        p.setSku("BEV-001");
        p.setPrice(new BigDecimal("10.00"));
        p.setTaxRatePercent(new BigDecimal("10.00"));
        p.setStockQuantity(20);
        p.setActive(true);

        Customer c = new Customer();
        c.setId(2L);
        c.setName("Alex");
        c.setLoyaltyPoints(5);

        when(productService.getProductEntity(1L)).thenReturn(p);
        when(customerService.getCustomerEntity(2L)).thenReturn(c);
        when(orderRepository.save(any(PosOrder.class))).thenAnswer(inv -> {
            PosOrder o = inv.getArgument(0);
            o.setId(100L);
            return o;
        });

        CreateOrderRequest req = new CreateOrderRequest(
                2L, "Jane", PaymentMethod.CASH, BigDecimal.ZERO, new BigDecimal("25.00"), null,
                List.of(new CreateOrderItemRequest(1L, 2, BigDecimal.ZERO))
        );

        OrderResponse res = orderService.createOrder(req);

        assertThat(res.subtotal()).isEqualByComparingTo("20.00");
        assertThat(res.taxAmount()).isEqualByComparingTo("2.00");
        assertThat(res.totalAmount()).isEqualByComparingTo("22.00");
        assertThat(res.changeAmount()).isEqualByComparingTo("3.00");
        assertThat(p.getStockQuantity()).isEqualTo(18);
        assertThat(c.getLoyaltyPoints()).isEqualTo(7);
    }

    @Test
    void createOrderFailsOnInsufficientStockOrTenderedLessThanTotal() {
        Product p = new Product();
        p.setId(1L);
        p.setName("Coffee");
        p.setPrice(new BigDecimal("10.00"));
        p.setTaxRatePercent(BigDecimal.ZERO);
        p.setStockQuantity(1);
        p.setActive(true);
        when(productService.getProductEntity(1L)).thenReturn(p);

        CreateOrderRequest insufficientStockReq = new CreateOrderRequest(
                null, "Jane", PaymentMethod.CASH, null, null, null,
                List.of(new CreateOrderItemRequest(1L, 5, null))
        );
        assertThatThrownBy(() -> orderService.createOrder(insufficientStockReq))
                .isInstanceOf(ConflictException.class);

        CreateOrderRequest lowTenderReq = new CreateOrderRequest(
                null, "Jane", PaymentMethod.CASH, null, new BigDecimal("5.00"), null,
                List.of(new CreateOrderItemRequest(1L, 1, null))
        );
        assertThatThrownBy(() -> orderService.createOrder(lowTenderReq))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void refundOrderRestoresStockAndMarksRefunded() {
        Product p = new Product();
        p.setId(1L);
        p.setStockQuantity(10);
        OrderItem item = new OrderItem();
        item.setProduct(p);
        item.setQuantity(3);

        PosOrder order = new PosOrder();
        order.setId(50L);
        order.setOrderNumber("POS-1");
        order.setStatus(OrderStatus.COMPLETED);
        order.setPaymentMethod(PaymentMethod.CASH);
        order.setTotalAmount(new BigDecimal("30.00"));
        order.addItem(item);

        when(orderRepository.findById(50L)).thenReturn(Optional.of(order));
        when(orderRepository.save(any(PosOrder.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse res = orderService.refundOrder(50L);

        assertThat(res.status()).isEqualTo(OrderStatus.REFUNDED);
        assertThat(p.getStockQuantity()).isEqualTo(13);
    }
}
