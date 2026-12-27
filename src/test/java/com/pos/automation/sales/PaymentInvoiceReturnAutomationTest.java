package com.pos.automation.sales;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PaymentInvoiceReturnAutomationTest extends BaseApiAutomationTest {

    @Test
    void paymentsPaytmWebhookInvoicesAndReturnsRestockFlow() throws Exception {
        String id = uid();
        MvcResult prodRes = apiPost("/products", Map.of(
                "name", "PayProd " + id,
                "sku", "PAY-" + id,
                "price", 50.00,
                "stockQuantity", 10
        )).andExpect(status().isCreated()).andReturn();
        long prodId = readJson(prodRes).get("id").asLong();

        MvcResult saleRes = apiPost("/sales", Map.of(
                "cashierName", "Cashier",
                "paymentMethod", "SPLIT",
                "amountTendered", 50.00,
                "items", List.of(Map.of("productId", prodId, "quantity", 1))
        )).andExpect(status().isCreated()).andReturn();
        long orderId = readJson(saleRes).get("id").asLong();

        apiGet("/payment-methods").andExpect(status().isOk());

        MvcResult initRes = apiPost("/payments/initiate", Map.of(
                "orderId", orderId,
                "method", "PAYTM",
                "amount", 50.00
        )).andExpect(status().isCreated()).andReturn();
        long payId = readJson(initRes).get("id").asLong();
        String providerRef = readJson(initRes).get("providerReference").asText();

        mockMvc.perform(post("/api/v1/payments/paytm/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("ORDERID", providerRef, "STATUS", "TXN_SUCCESS"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.received").value(true));

        apiGet("/payments/" + payId + "/status")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        apiPost("/payments/split", Map.of(
                "orderId", orderId,
                "parts", List.of(
                        Map.of("method", "CASH", "amount", 20.00),
                        Map.of("method", "UPI", "amount", 30.00)
                )
        )).andExpect(status().isCreated());

        apiGet("/payments/reconciliation").andExpect(status().isOk());

        MvcResult genericPaymentRes = apiPost("/payments", Map.of(
                "orderId", orderId,
                "method", "CARD",
                "amount", 1.00
        )).andExpect(status().isCreated()).andReturn();
        long genericPaymentId = readJson(genericPaymentRes).get("id").asLong();
        apiPost("/refunds", Map.of(
                "paymentId", genericPaymentId,
                "amount", 0.50,
                "reason", "Partial test refund"
        )).andExpect(status().isCreated());
        apiPost("/refunds", Map.of(
                "paymentId", genericPaymentId,
                "amount", 0.60
        )).andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/webhooks/payments/unconfigured")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("event", "test"))))
                .andExpect(status().isNotImplemented());

        // Invoices
        MvcResult invRes = apiPost("/invoices", Map.of("orderId", orderId))
                .andExpect(status().isCreated()).andReturn();
        long invId = readJson(invRes).get("id").asLong();

        apiGet("/invoices/" + invId + "/pdf")
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));
        apiGet("/invoices/" + invId + "/receipt").andExpect(status().isOk());
        apiPost("/invoices/" + invId + "/email", Map.of("email", "buyer@example.com")).andExpect(status().isOk());
        apiGet("/invoices/" + invId + "/credit-notes").andExpect(status().isOk());
        apiGet("/invoice-templates").andExpect(status().isOk());

        // Returns & Restock
        MvcResult retRes = apiPost("/returns", Map.of(
                "orderId", orderId,
                "refundAmount", 50.00,
                "reason", "Defective",
                "items", List.of(Map.of("productId", prodId, "quantity", 1))
        )).andExpect(status().isCreated()).andReturn();
        long retId = readJson(retRes).get("id").asLong();

        apiPost("/returns/" + retId + "/approve", null).andExpect(jsonPath("$.status").value("APPROVED"));
        apiPost("/returns/" + retId + "/refund", null).andExpect(jsonPath("$.status").value("REFUNDED"));
        apiPost("/returns/" + retId + "/restock", null).andExpect(jsonPath("$.status").value("RESTOCKED"));
        apiGet("/refunds").andExpect(status().isOk());
        apiGet("/products/" + prodId).andExpect(jsonPath("$.stockQuantity").value(10));
    }
}
