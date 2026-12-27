package com.pos.automation.platform;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RemainingEndpointsAutomationTest extends BaseApiAutomationTest {

    @Test
    void verifyAllRemainingUpdateCancelRejectAndSettingsEndpoints() throws Exception {
        String id = uid();

        // Organizations & Stores PUT
        apiPut("/organizations/1", Map.of("name", "Default Retail Group", "currencyCode", "INR")).andExpect(status().isOk());
        apiPut("/stores/1", Map.of("organizationId", 1, "code", "STR-001", "name", "Main Flagship Store", "stateCode", "27"))
                .andExpect(status().isOk());

        // Products PUT & Categories PUT
        MvcResult pRes = apiPost("/products", Map.of(
                "name", "RemProd " + id, "sku", "REM-" + id, "price", 10.00, "stockQuantity", 20
        )).andExpect(status().isCreated()).andReturn();
        long pId = readJson(pRes).get("id").asLong();
        apiPut("/products/" + pId, Map.of(
                "name", "RemProdUpd " + id, "sku", "REM-" + id, "price", 11.00, "stockQuantity", 20
        )).andExpect(status().isOk());
        apiPatch("/products/" + pId + "/stock", Map.of("delta", 2, "reason", "Adjust")).andExpect(status().isOk());

        // Customers PUT + Archive + Invoices
        MvcResult cRes = apiPost("/customers", Map.of("name", "RemCust " + id, "phone", "97" + id.replaceAll("[^0-9]", "0") + "11"))
                .andExpect(status().isCreated()).andReturn();
        long cId = readJson(cRes).get("id").asLong();
        apiPut("/customers/" + cId, Map.of("name", "RemCustUpd " + id)).andExpect(status().isOk());
        apiGet("/customers/" + cId + "/invoices").andExpect(status().isOk());
        apiDelete("/customers/" + cId).andExpect(status().isNoContent());

        // Legacy Orders: create -> get by id -> get by number -> refund
        MvcResult ordRes = apiPost("/orders", Map.of(
                "cashierName", "Admin", "paymentMethod", "CASH", "amountTendered", 20.00,
                "items", List.of(Map.of("productId", pId, "quantity", 1))
        )).andExpect(status().isCreated()).andReturn();
        long ordId = readJson(ordRes).get("id").asLong();
        String ordNum = readJson(ordRes).get("orderNumber").asText();
        apiGet("/orders/" + ordId).andExpect(status().isOk());
        apiGet("/orders/number/" + ordNum).andExpect(status().isOk());
        apiPost("/orders/" + ordId + "/refund", null).andExpect(status().isOk());

        // Suppliers PUT/DELETE + PO PUT/cancel + StockTransfer cancel
        MvcResult sRes = apiPost("/suppliers", Map.of("name", "Sup " + id)).andExpect(status().isCreated()).andReturn();
        long sId = readJson(sRes).get("id").asLong();
        apiPut("/suppliers/" + sId, Map.of("name", "SupUpd " + id)).andExpect(status().isOk());

        MvcResult poRes = apiPost("/purchase-orders", Map.of(
                "supplierId", sId, "storeId", 1, "items", List.of(Map.of("productId", pId, "quantity", 5, "unitCost", 4.00))
        )).andExpect(status().isCreated()).andReturn();
        long poId = readJson(poRes).get("id").asLong();
        apiPut("/purchase-orders/" + poId, Map.of(
                "supplierId", sId, "storeId", 1, "items", List.of(Map.of("productId", pId, "quantity", 6, "unitCost", 4.00))
        )).andExpect(status().isOk());
        apiPost("/purchase-orders/" + poId + "/cancel", null).andExpect(jsonPath("$.status").value("CANCELLED"));
        apiDelete("/suppliers/" + sId).andExpect(status().isNoContent());

        MvcResult trfRes = apiPost("/stock-transfers", Map.of(
                "fromStoreId", 1, "toStoreId", 2, "items", List.of(Map.of("productId", pId, "quantity", 1))
        )).andExpect(status().isCreated()).andReturn();
        long trfId = readJson(trfRes).get("id").asLong();
        apiPost("/stock-transfers/" + trfId + "/cancel", null).andExpect(jsonPath("$.status").value("CANCELLED"));

        // Inventory counts PUT
        MvcResult cntRes = apiPost("/inventory/counts", Map.of(
                "storeId", 1, "items", List.of(Map.of("productId", pId, "countedQuantity", 20))
        )).andExpect(status().isCreated()).andReturn();
        long cntId = readJson(cntRes).get("id").asLong();
        apiPut("/inventory/counts/" + cntId, Map.of(
                "storeId", 1, "items", List.of(Map.of("productId", pId, "countedQuantity", 22))
        )).andExpect(status().isOk());

        // Payments cash, cancel, refund, refunds
        MvcResult cashPay = apiPost("/payments/cash", Map.of("orderId", ordId, "amount", 11.00))
                .andExpect(status().isCreated()).andReturn();
        long payId = readJson(cashPay).get("id").asLong();
        apiGet("/payments/" + payId).andExpect(status().isOk());
        apiPost("/payments/" + payId + "/refund", Map.of("amount", 11.00, "reason", "Refund"))
                .andExpect(status().isCreated());
        apiGet("/payments/" + payId + "/refunds").andExpect(status().isOk());
        apiPost("/payments/" + payId + "/cancel", null).andExpect(status().isOk());

        // Invoice templates PUT + Return reject
        apiPut("/invoice-templates/1", Map.of("name", "80mm Thermal", "headerText", "Hi", "footerText", "Bye"))
                .andExpect(status().isOk());
        MvcResult retRes = apiPost("/returns", Map.of(
                "orderId", ordId, "refundAmount", 5.00, "items", List.of(Map.of("productId", pId, "quantity", 1))
        )).andExpect(status().isCreated()).andReturn();
        long retId = readJson(retRes).get("id").asLong();
        apiGet("/returns/" + retId).andExpect(status().isOk());
        apiPost("/returns/" + retId + "/reject", null).andExpect(jsonPath("$.status").value("REJECTED"));

        // Discounts PUT, Promotions PUT, TaxRate PUT
        MvcResult dRes = apiPost("/discounts", Map.of("name", "D-" + id, "code", "DC-" + id, "value", 5.00))
                .andExpect(status().isCreated()).andReturn();
        long dId = readJson(dRes).get("id").asLong();
        apiPut("/discounts/" + dId, Map.of("name", "D2-" + id, "code", "DC-" + id, "value", 6.00)).andExpect(status().isOk());

        MvcResult prRes = apiPost("/promotions", Map.of("title", "PR-" + id, "couponCode", "CP-" + id, "discountPercent", 5.00))
                .andExpect(status().isCreated()).andReturn();
        long prId = readJson(prRes).get("id").asLong();
        apiPut("/promotions/" + prId, Map.of("title", "PR2-" + id, "couponCode", "CP-" + id, "discountPercent", 10.00)).andExpect(status().isOk());
        apiPut("/tax-rates/1", Map.of("name", "GST 5%", "ratePercent", 5.00)).andExpect(status().isOk());

        // Expenses PUT & DELETE (draft)
        MvcResult expRes = apiPost("/expenses", Map.of(
                "storeId", 1, "categoryId", 1, "title", "DraftExp-" + id, "amount", 15.00, "expenseDate", LocalDate.now().toString()
        )).andExpect(status().isCreated()).andReturn();
        long expId = readJson(expRes).get("id").asLong();
        apiPut("/expenses/" + expId, Map.of(
                "storeId", 1, "categoryId", 1, "title", "DraftExp2-" + id, "amount", 20.00, "expenseDate", LocalDate.now().toString()
        )).andExpect(status().isOk());
        apiDelete("/expenses/" + expId).andExpect(status().isNoContent());

        // Notifications read-all, Settings receipt/payment, Loyalty programs, Plans upgrade, Bulk file upload, Audit logs by id/user/store
        apiPatch("/notifications/read-all", null).andExpect(status().isOk());
        apiPut("/settings/receipt", Map.of("showLogo", "true")).andExpect(status().isOk());
        apiGet("/settings/receipt").andExpect(status().isOk());
        apiPut("/settings/payment", Map.of("cashEnabled", "true")).andExpect(status().isOk());
        apiGet("/settings/payment").andExpect(status().isOk());
        apiPost("/loyalty/programs", Map.of("name", "VIP-" + id)).andExpect(status().isCreated());
        apiPut("/plans/1", Map.of("name", "Starter", "monthlyPrice", 29.00)).andExpect(status().isOk());

        MvcResult subRes = apiPost("/subscriptions", Map.of("organizationId", 1, "planId", 1))
                .andExpect(status().isCreated()).andReturn();
        long subId = readJson(subRes).get("id").asLong();
        apiPost("/subscriptions/" + subId + "/upgrade", Map.of("newPlanId", 2)).andExpect(status().isOk());

        MockMultipartFile f1 = new MockMultipartFile("files", "a.txt", "text/plain", "A".getBytes());
        MockMultipartFile f2 = new MockMultipartFile("files", "b.txt", "text/plain", "B".getBytes());
        mockMvc.perform(multipart("/api/v1/files/bulk-upload").file(f1).file(f2).header("Authorization", adminBearerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.length()").value(2));

        apiGet("/audit-logs/users/1").andExpect(status().isOk());
        apiGet("/audit-logs/stores/1").andExpect(status().isOk());
    }
}
