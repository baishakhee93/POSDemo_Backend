package com.pos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class PosApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String bearerToken;

    @BeforeEach
    void authenticate() throws Exception {
        if (bearerToken != null) return;
        String loginBody = """
                {"email": "admin@pos.local", "password": "Admin@123"}
                """;
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();
        bearerToken = "Bearer " + objectMapper.readTree(loginRes.getResponse().getContentAsString())
                .get("accessToken").asText();
    }

    @Test
    void publicHealthAndVersionEndpointsWorkWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/v1/version"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void fullPosSalesCheckoutAndRefundFlow() throws Exception {
        String categoryBody = """
                {"name": "Dairy", "description": "Milk and cheese"}
                """;
        MvcResult catResult = mockMvc.perform(post("/api/v1/categories")
                        .header("Authorization", bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryBody))
                .andExpect(status().isCreated())
                .andReturn();

        long categoryId = objectMapper.readTree(catResult.getResponse().getContentAsString()).get("id").asLong();

        String productBody = """
                {
                  "name": "Whole Milk 1L",
                  "sku": "DRY-100",
                  "barcode": "9900112233445",
                  "categoryId": %d,
                  "price": 4.00,
                  "costPrice": 2.20,
                  "taxRatePercent": 10.00,
                  "stockQuantity": 20,
                  "lowStockThreshold": 5
                }
                """.formatted(categoryId);

        MvcResult prodResult = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productBody))
                .andExpect(status().isCreated())
                .andReturn();

        long productId = objectMapper.readTree(prodResult.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(get("/api/v1/products/barcode/9900112233445")
                        .header("Authorization", bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("DRY-100"));

        String saleBody = """
                {
                  "cashierName": "Jane",
                  "paymentMethod": "CASH",
                  "amountTendered": 20.00,
                  "items": [
                    { "productId": %d, "quantity": 3 }
                  ]
                }
                """.formatted(productId);

        MvcResult saleResult = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saleBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.totalAmount").value(13.20))
                .andExpect(jsonPath("$.changeAmount").value(6.80))
                .andReturn();

        JsonNode saleJson = objectMapper.readTree(saleResult.getResponse().getContentAsString());
        long saleId = saleJson.get("id").asLong();

        mockMvc.perform(get("/api/v1/products/" + productId)
                        .header("Authorization", bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(17));

        mockMvc.perform(post("/api/v1/sales/" + saleId + "/void")
                        .header("Authorization", bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VOIDED"));

        mockMvc.perform(get("/api/v1/products/" + productId)
                        .header("Authorization", bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(20));
    }

    @Test
    void taxCalculationAndOfflineSyncBootstrapWork() throws Exception {
        String taxReq = """
                {"amount": 118.00, "ratePercent": 18.00, "taxInclusive": true, "interState": false}
                """;
        mockMvc.perform(post("/api/v1/tax/calculate")
                        .header("Authorization", bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(taxReq))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.baseAmount").value(100.00))
                .andExpect(jsonPath("$.cgstAmount").value(9.00))
                .andExpect(jsonPath("$.sgstAmount").value(9.00));

        mockMvc.perform(get("/api/v1/sync/bootstrap")
                        .header("Authorization", bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cursor").isNotEmpty())
                .andExpect(jsonPath("$.products", hasSize(greaterThanOrEqualTo(4))));
    }
}
