package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Cart;
import com.pos.entity.Product;
import com.pos.repository.CartRepository;
import com.pos.service.ProductService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartControllerTest {

    @Mock private CartRepository cartRepository;
    @Mock private ProductService productService;

    @InjectMocks
    private CartController controller;

    @Test
    void createAddItemHoldResumeAndCalculateCart() {
        Cart cart = new Cart();
        ReflectionTestUtils.setField(cart, "id", 1L);
        Product p = new Product();
        p.setId(1L);
        p.setName("Espresso");
        p.setPrice(new BigDecimal("10.00"));
        p.setTaxRatePercent(new BigDecimal("10.00"));

        when(cartRepository.save(any(Cart.class))).thenAnswer(inv -> {
            Cart c = inv.getArgument(0);
            if (c.getId() == null) ReflectionTestUtils.setField(c, "id", 1L);
            return c;
        });
        when(cartRepository.saveAndFlush(any(Cart.class))).thenAnswer(inv -> {
            Cart c = inv.getArgument(0);
            if (c.getId() == null) ReflectionTestUtils.setField(c, "id", 1L);
            return c;
        });
        when(cartRepository.findById(1L)).thenReturn(Optional.of(cart));
        when(productService.getProductEntity(1L)).thenReturn(p);

        var created = controller.create(new CartController.CreateCartRequest(1L, 1L, "Cashier"));
        assertThat(created.getStatusCode().value()).isEqualTo(201);

        var afterAdd = controller.addItem(1L, new CartController.AddCartItemRequest(1L, 2));
        assertThat((BigDecimal) afterAdd.get("subtotal")).isEqualByComparingTo("20.00");
        assertThat((BigDecimal) afterAdd.get("taxAmount")).isEqualByComparingTo("2.00");
        assertThat((BigDecimal) afterAdd.get("totalAmount")).isEqualByComparingTo("22.00");

        assertThat(controller.hold(1L)).containsEntry("status", "HELD");
        assertThat(controller.resume(1L)).containsEntry("status", "ACTIVE");
    }
}
