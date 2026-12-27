package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.DiscountRule;
import com.pos.entity.Promotion;
import com.pos.exception.BadRequestException;
import com.pos.repository.DiscountRuleRepository;
import com.pos.repository.PromotionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DiscountPromotionControllerTest {

    @Mock private DiscountRuleRepository discountRepository;
    @Mock private PromotionRepository promotionRepository;

    @InjectMocks
    private DiscountPromotionController controller;

    @Test
    void validateDiscountAndCouponWork() {
        DiscountRule rule = new DiscountRule();
        rule.setCode("SAVE10");
        rule.setDiscountType("PERCENTAGE");
        rule.setValue(new BigDecimal("10.00"));
        rule.setMinOrderAmount(new BigDecimal("20.00"));
        rule.setActive(true);

        when(discountRepository.findByCodeIgnoreCaseAndActiveTrue("save10")).thenReturn(Optional.of(rule));

        var res = controller.validateDiscount(new DiscountPromotionController.ValidateCodeRequest("save10", new BigDecimal("50.00")));
        assertThat(res).containsEntry("valid", true);
        assertThat((BigDecimal) res.get("discountAmount")).isEqualByComparingTo("5.00");

        assertThatThrownBy(() -> controller.validateDiscount(
                new DiscountPromotionController.ValidateCodeRequest("save10", new BigDecimal("10.00"))
        )).isInstanceOf(BadRequestException.class);

        Promotion promo = new Promotion();
        promo.setTitle("Weekend");
        promo.setCouponCode("WKND");
        promo.setDiscountPercent(new BigDecimal("15.00"));
        when(promotionRepository.findByCouponCodeIgnoreCaseAndActiveTrue("wknd")).thenReturn(Optional.of(promo));

        var couponRes = controller.validateCoupon(new DiscountPromotionController.ValidateCodeRequest("wknd", null));
        assertThat(couponRes).containsEntry("valid", true);
    }
}
