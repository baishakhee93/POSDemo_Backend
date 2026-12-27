package com.pos.automation.pricing;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiscountTaxAutomationTest extends BaseApiAutomationTest {

    @Test
    void discountsPromotionsAndGstTaxEndpointsAutomation() throws Exception {
        String id = uid();
        MvcResult discRes = apiPost("/discounts", Map.of(
                "name", "AutoDisc " + id,
                "code", "DISC" + id,
                "discountType", "PERCENTAGE",
                "value", 10.00,
                "minOrderAmount", 20.00,
                "active", true
        )).andExpect(status().isCreated()).andReturn();
        long discId = readJson(discRes).get("id").asLong();

        apiPost("/discounts/validate", Map.of("code", "DISC" + id, "orderSubtotal", 100.00))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.discountAmount").value(10.00));

        apiDelete("/discounts/" + discId).andExpect(status().isNoContent());

        apiPost("/promotions", Map.of(
                "title", "Promo " + id,
                "couponCode", "PROMO" + id,
                "discountPercent", 15.00,
                "active", true
        )).andExpect(status().isCreated());

        apiPost("/coupons/validate", Map.of("code", "PROMO" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));

        apiPost("/tax-rates", Map.of("name", "GST-" + id, "ratePercent", 12.00, "taxInclusive", false, "active", true))
                .andExpect(status().isCreated());
        apiPost("/tax-groups", Map.of("name", "TG-" + id, "description", "Group", "taxRateIds", "1"))
                .andExpect(status().isCreated());
        apiGet("/tax/hsn-codes").andExpect(status().isOk());

        apiPost("/tax/calculate", Map.of(
                "amount", 118.00,
                "ratePercent", 18.00,
                "taxInclusive", true,
                "interState", false
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseAmount").value(100.00))
                .andExpect(jsonPath("$.cgstAmount").value(9.00))
                .andExpect(jsonPath("$.sgstAmount").value(9.00));

        apiPost("/tax/calculate", Map.of(
                "amount", 100.00,
                "ratePercent", 18.00,
                "taxInclusive", false,
                "interState", true
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.igstAmount").value(18.00))
                .andExpect(jsonPath("$.totalAmount").value(118.00));
    }
}
