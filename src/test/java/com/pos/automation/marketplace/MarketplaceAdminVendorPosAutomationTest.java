package com.pos.automation.marketplace;

import com.fasterxml.jackson.databind.JsonNode;
import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MarketplaceAdminVendorPosAutomationTest extends BaseApiAutomationTest {

    @Test
    void fullRegistrationAdminVendorCustomerMarketplaceAndPosRegisterFlow() throws Exception {
        String id = uid();
        String custEmail = "cust_mkt_" + id + "@example.com";
        String vendorEmail = "vendor_mkt_" + id + "@example.com";

        // 1. Register Customer & Vendor
        MvcResult custReg = mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Market Customer " + id,
                                "email", custEmail,
                                "phone", "91000" + id.substring(0, 5),
                                "password", "Cust@123"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long custUserId = readJson(custReg).get("userId").asLong();

        MvcResult vendorReg = mockMvc.perform(post("/api/v1/vendors/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ownerName", "Vendor Owner " + id),
                                Map.entry("email", vendorEmail),
                                Map.entry("phone", "92000" + id.substring(0, 5)),
                                Map.entry("password", "Vendor@123"),
                                Map.entry("organizationName", "Vendor Org " + id),
                                Map.entry("storeName", "Vendor Store " + id),
                                Map.entry("businessCategory", "Grocery"),
                                Map.entry("storeValue", 50000),
                                Map.entry("address", "123 Market Street"),
                                Map.entry("stateCode", "27"),
                                Map.entry("gstin", "27AABCU9603R1ZM")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long vendorUserId = readJson(vendorReg).get("userId").asLong();

        // 2. Super Admin reviews & approves both + /me + /admin/*
        apiGet("/me").andExpect(status().isOk()).andExpect(jsonPath("$.email").value("admin@pos.local"));
        apiGet("/admin/dashboard").andExpect(status().isOk());
        apiGet("/admin/vendors?status=PENDING")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + vendorUserId + ")].ownerName").value("Vendor Owner " + id))
                .andExpect(jsonPath("$[?(@.id==" + vendorUserId + ")].storeName").value("Vendor Store " + id))
                .andExpect(jsonPath("$[?(@.id==" + vendorUserId + ")].category").value("Grocery"))
                .andExpect(jsonPath("$[?(@.id==" + vendorUserId + ")].businessAddress").value("123 Market Street"))
                .andExpect(jsonPath("$[?(@.id==" + vendorUserId + ")].storeValue").value(50000.0));
        apiGet("/admin/vendors/" + vendorUserId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Vendor Owner " + id))
                .andExpect(jsonPath("$.storeName").value("Vendor Store " + id))
                .andExpect(jsonPath("$.category").value("Grocery"))
                .andExpect(jsonPath("$.businessCategory").value("Grocery"))
                .andExpect(jsonPath("$.address").value("123 Market Street"))
                .andExpect(jsonPath("$.businessAddress").value("123 Market Street"))
                .andExpect(jsonPath("$.storeValue").value(50000))
                .andExpect(jsonPath("$.estimatedStoreValue").value(50000))
                .andExpect(jsonPath("$.stores[0].businessCategory").value("Grocery"))
                .andExpect(jsonPath("$.stores[0].businessAddress").value("123 Market Street"))
                .andExpect(jsonPath("$.stores[0].storeValue").value(50000));
        apiPost("/admin/vendors/" + vendorUserId + "/decisions", Map.of("status", "APPROVED", "reason", "Verified KYC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        apiGet("/admin/users?status=PENDING").andExpect(status().isOk());
        apiGet("/admin/users/" + custUserId).andExpect(status().isOk());
        apiPost("/admin/users/" + custUserId + "/decisions", Map.of("status", "APPROVED", "reason", "Approved"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        apiGet("/admin/activity").andExpect(status().isOk());
        apiGet("/admin/orders").andExpect(status().isOk());
        apiGet("/admin/disputes").andExpect(status().isOk());

        // 3. Vendor logs in and manages staff, products, inventory
        String vendorBearer = loginAndGetBearer(vendorEmail, "Vendor@123");

        mockMvc.perform(get("/api/v1/vendor/dashboard").header("Authorization", vendorBearer))
                .andExpect(status().isOk());

        MvcResult staffRes = mockMvc.perform(post("/api/v1/vendor/staff")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Staff " + id,
                                "email", "staff_" + id + "@vendor.local",
                                "phone", "93000" + id.substring(0, 5),
                                "password", "Staff@123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long staffId = readJson(staffRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/vendor/staff").header("Authorization", vendorBearer)).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/vendor/staff/" + staffId)
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk());

        MvcResult vProdRes = mockMvc.perform(post("/api/v1/vendor/products")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Vendor Coffee " + id,
                                "sku", "VND-" + id,
                                "barcode", "VBC-" + id,
                                "price", 25.00,
                                "costPrice", 12.00,
                                "taxRatePercent", 10.00,
                                "stockQuantity", 30,
                                "lowStockThreshold", 5,
                                "active", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long vProdId = readJson(vProdRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/vendor/products").header("Authorization", vendorBearer)).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/vendor/products/" + vProdId)
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Vendor Coffee Updated " + id,
                                "sku", "VND-" + id,
                                "barcode", "VBC-" + id,
                                "price", 25.00,
                                "taxRatePercent", 10.00,
                                "stockQuantity", 35,
                                "active", true
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/vendor/inventory").header("Authorization", vendorBearer)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/vendor/stock-movements")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "productId", vProdId,
                                "quantityDelta", 5,
                                "reason", "Restock"
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/vendor/stock-movements").header("Authorization", vendorBearer)).andExpect(status().isOk());

        // 4. Customer logs in, manages address + cart + quote + marketplace order
        String custBearer = loginAndGetBearer(custEmail, "Cust@123");

        MvcResult addrRes = mockMvc.perform(post("/api/v1/addresses")
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recipientName", "Customer " + id,
                                "phone", "9100012345",
                                "line1", "42 MG Road",
                                "city", "Pune",
                                "state", "MH",
                                "postalCode", "411001",
                                "defaultAddress", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long addrId = readJson(addrRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/addresses").header("Authorization", custBearer)).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/addresses/" + addrId)
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recipientName", "Customer Updated " + id,
                                "phone", "9100012345",
                                "line1", "43 MG Road",
                                "city", "Pune",
                                "state", "MH",
                                "postalCode", "411001",
                                "defaultAddress", true
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/cart").header("Authorization", custBearer)).andExpect(status().isOk());
        MvcResult cartAddRes = mockMvc.perform(post("/api/v1/cart/items")
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", vProdId, "quantity", 2))))
                .andExpect(status().isOk())
                .andReturn();
        long custCartItemId = readJson(cartAddRes).get("items").get(0).get("id").asLong();

        mockMvc.perform(patch("/api/v1/cart/items/" + custCartItemId)
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/checkout/quote")
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "addressId", addrId,
                                "items", List.of(Map.of("productId", vProdId, "quantity", 2))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(55.00));

        MvcResult mktOrderRes = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "addressId", addrId,
                                "items", List.of(Map.of("productId", vProdId, "quantity", 2))
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode mktOrder = readJson(mktOrderRes);
        long mktOrderId = mktOrder.get("id").asLong();
        String mktOrderNum = mktOrder.get("orderNumber").asText();
        long fulfillmentId = mktOrder.get("fulfillments").get(0).get("id").asLong();

        mockMvc.perform(get("/api/v1/orders").header("Authorization", custBearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/orders/" + mktOrderId).header("Authorization", custBearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/orders/number/" + mktOrderNum).header("Authorization", custBearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/orders/" + mktOrderId + "/tracking").header("Authorization", custBearer)).andExpect(status().isOk());

        // 5. Vendor fulfills order -> PROCESSING -> SHIPPED -> DELIVERED
        mockMvc.perform(get("/api/v1/vendor/orders").header("Authorization", vendorBearer)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/vendor/orders/" + fulfillmentId).header("Authorization", vendorBearer)).andExpect(status().isOk());

        for (Map<String, String> tr : List.of(
                Map.of("status", "PROCESSING"),
                Map.of("status", "SHIPPED", "carrier", "BlueDart", "trackingNumber", "BD-" + id),
                Map.of("status", "DELIVERED")
        )) {
            mockMvc.perform(post("/api/v1/vendor/orders/" + fulfillmentId + "/transitions")
                            .header("Authorization", vendorBearer)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(tr)))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/v1/vendor/payouts").header("Authorization", vendorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        // 6. Customer return + review + cart/address cleanup
        MvcResult custRetRes = mockMvc.perform(post("/api/v1/orders/" + mktOrderId + "/returns")
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "items", List.of(Map.of("productId", vProdId, "quantity", 1)),
                                "reason", "Damaged box"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long custReturnId = readJson(custRetRes).get("id").asLong();

        mockMvc.perform(post("/api/v1/products/" + vProdId + "/reviews")
                        .header("Authorization", custBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rating", 5, "comment", "Great!"))))
                .andExpect(status().isCreated());

        mockMvc.perform(delete("/api/v1/cart/items/" + custCartItemId).header("Authorization", custBearer))
                .andExpect(status().isOk());

        // Super Admin resolves dispute
        apiGet("/admin/disputes").andExpect(status().isOk());
        apiPatch("/admin/disputes/" + custReturnId, Map.of("status", "RESOLVED", "resolution", "Approved replacement"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // 7. POS Register endpoints (/api/v1/pos/*) as admin
        apiGet("/pos/products").andExpect(status().isOk());
        apiGet("/pos/products?barcode=8901001000011").andExpect(status().isOk());
        apiPost("/pos/sales/quote", Map.of(
                "paymentMethod", "CASH",
                "items", List.of(Map.of("productId", 1, "quantity", 1))
        )).andExpect(status().isOk());

        MvcResult posSaleRes = apiPost("/pos/sales", Map.of(
                "cashierName", "POS Admin",
                "paymentMethod", "CARD",
                "amountTendered", 20.00,
                "items", List.of(Map.of("productId", 1, "quantity", 2))
        )).andExpect(status().isCreated()).andReturn();
        long posSaleId = readJson(posSaleRes).get("id").asLong();

        apiGet("/pos/sales").andExpect(status().isOk());
        apiGet("/pos/sales/" + posSaleId).andExpect(status().isOk());
        apiGet("/pos/sales/" + posSaleId + "/receipt").andExpect(status().isOk());
        apiPost("/pos/sales/" + posSaleId + "/returns", Map.of(
                "items", List.of(Map.of("productId", 1, "quantity", 1)),
                "reason", "Customer changed mind"
        )).andExpect(status().isCreated());
        apiGet("/pos/reports/sales").andExpect(status().isOk());
        apiGet("/pos/reports/shifts").andExpect(status().isOk());

        // Payment webhook unconfigured adapter returns 501 (expected contract)
        mockMvc.perform(post("/api/v1/webhooks/payments/stripe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"charge.succeeded\"}"))
                .andExpect(status().isNotImplemented());
    }
}
