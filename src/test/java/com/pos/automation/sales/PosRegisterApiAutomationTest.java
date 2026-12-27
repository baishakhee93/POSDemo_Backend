package com.pos.automation.sales;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PosRegisterApiAutomationTest extends BaseApiAutomationTest {

    @Test
    void posQuoteCashChangeBarcodeShiftAndReturnRoutesWork() throws Exception {
        String id = uid();
        MvcResult productResult = apiPost("/products", Map.of(
                "name", "Register Item " + id,
                "sku", "REG-" + id,
                "barcode", "BAR-" + id,
                "price", 8.00,
                "taxRatePercent", 0.00,
                "stockQuantity", 5
        )).andExpect(status().isCreated()).andReturn();
        long productId = readJson(productResult).get("id").asLong();

        Map<String, Object> request = Map.of(
                "paymentMethod", "CASH",
                "items", List.of(Map.of("productId", productId, "quantity", 2))
        );
        apiPost("/pos/sales/quote", request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(16.00));

        MvcResult saleResult = apiPost("/pos/sales", request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(16.00))
                .andReturn();
        long saleId = readJson(saleResult).get("id").asLong();

        apiPost("/pos/sales/" + saleId + "/cash-payments", Map.of("amountReceived", 20.00))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.change").value(4.00));
        apiGet("/pos/products?barcode=BAR-" + id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(productId));
        apiGet("/pos/sales/" + saleId + "/receipt").andExpect(status().isOk());

        apiPost("/pos/sales/" + saleId + "/returns",
                        Map.of("items", List.of(Map.of("productId", productId, "quantity", 1)), "reason", "Damaged"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.refundAmount").value(8.00));
        apiPost("/pos/sales/" + saleId + "/returns",
                        Map.of("items", List.of(Map.of("productId", productId, "quantity", 2))))
                .andExpect(status().isConflict());

        MvcResult registers = apiGet("/pos/registers").andExpect(status().isOk()).andReturn();
        long registerId = readJson(registers).get(0).get("id").asLong();
        MvcResult shiftResult = apiPost("/pos/shifts", Map.of(
                "registerId", registerId,
                "storeId", 1,
                "openingCash", 20.00
        )).andExpect(status().isCreated()).andReturn();
        long shiftId = readJson(shiftResult).get("id").asLong();
        apiGet("/pos/shifts/current").andExpect(status().isOk());
        apiPost("/pos/shifts/" + shiftId + "/close", Map.of("closingCash", 20.00))
                .andExpect(status().isOk());
        apiGet("/pos/reports/sales").andExpect(status().isOk());
        apiGet("/pos/reports/shifts").andExpect(status().isOk());
    }
}
