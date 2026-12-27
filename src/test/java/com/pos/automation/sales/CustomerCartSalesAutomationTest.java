package com.pos.automation.sales;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomerCartSalesAutomationTest extends BaseApiAutomationTest {

    @Test
    void customerCartHoldResumeSalesCheckoutAndVoidFlow() throws Exception {
        String id = uid();
        MvcResult custRes = apiPost("/customers", Map.of(
                "name", "Cust " + id,
                "phone", "98" + id.replaceAll("[^0-9]", "0") + "12",
                "email", "cust_" + id + "@example.com"
        )).andExpect(status().isCreated()).andReturn();
        long custId = readJson(custRes).get("id").asLong();

        apiGet("/customers/search?q=" + id).andExpect(status().isOk());
        apiGet("/customers/" + custId + "/loyalty").andExpect(status().isOk());

        MvcResult prodRes = apiPost("/products", Map.of(
                "name", "SaleItem " + id,
                "sku", "SAL-" + id,
                "price", 10.00,
                "taxRatePercent", 10.00,
                "stockQuantity", 25
        )).andExpect(status().isCreated()).andReturn();
        long prodId = readJson(prodRes).get("id").asLong();

        // Cart + hold + resume
        MvcResult cartRes = apiPost("/carts", Map.of("storeId", 1, "customerId", custId, "cashierName", "Jane"))
                .andExpect(status().isCreated()).andReturn();
        long cartId = readJson(cartRes).get("id").asLong();

        MvcResult addRes = apiPost("/carts/" + cartId + "/items", Map.of("productId", prodId, "quantity", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(22.00))
                .andReturn();
        long cartItemId = readJson(addRes).get("items").get(0).get("id").asLong();

        apiPut("/carts/" + cartId + "/items/" + cartItemId, Map.of("quantity", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(33.00));

        apiPost("/carts/" + cartId + "/discount", Map.of("discountCode", "D1", "discountAmount", 3.00))
                .andExpect(status().isOk());
        apiPost("/carts/" + cartId + "/hold", null).andExpect(jsonPath("$.status").value("HELD"));
        apiGet("/carts/held").andExpect(status().isOk());
        apiPost("/carts/" + cartId + "/resume", null).andExpect(jsonPath("$.status").value("ACTIVE"));
        apiPost("/carts/" + cartId + "/calculate", null).andExpect(status().isOk());
        apiDelete("/carts/" + cartId).andExpect(status().isNoContent());

        // Sales checkout
        MvcResult saleRes = apiPost("/sales", Map.of(
                "customerId", custId,
                "cashierName", "Jane",
                "paymentMethod", "CASH",
                "amountTendered", 30.00,
                "items", List.of(Map.of("productId", prodId, "quantity", 2))
        ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(22.00))
                .andExpect(jsonPath("$.changeAmount").value(8.00))
                .andReturn();
        long saleId = readJson(saleRes).get("id").asLong();

        apiGet("/sales/today").andExpect(status().isOk());
        apiGet("/sales/search?q=POS-").andExpect(status().isOk());
        apiGet("/sales/" + saleId + "/items").andExpect(status().isOk());
        apiGet("/sales/" + saleId + "/payments").andExpect(status().isOk());
        apiGet("/sales/" + saleId + "/receipt")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(22.00));
        apiGet("/customers/" + custId + "/orders").andExpect(status().isOk());

        apiPost("/sales/" + saleId + "/void", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VOIDED"));
        apiGet("/products/" + prodId).andExpect(jsonPath("$.stockQuantity").value(25));
    }
}
