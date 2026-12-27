package com.pos.automation.marketplace;

import com.fasterxml.jackson.databind.JsonNode;
import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class StorefrontAndMissingApisAutomationTest extends BaseApiAutomationTest {

    @Test
    void coversStorefrontCheckoutBuyersVendorStoreAdminPayoutsAndIdempotency() throws Exception {
        String id = uid();

        // 1. CORS preflight & anonymous guest storefront access (no Authorization header)
        mockMvc.perform(options("/api/v1/storefront/products")
                        .header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));

        mockMvc.perform(get("/api/v1/storefront/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
        mockMvc.perform(get("/api/v1/storefront/products/search").param("q", "Trail"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("VND-001"));
        mockMvc.perform(get("/api/v1/storefront/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/storefront/categories/tree")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/storefront/brands")).andExpect(status().isOk());

        // 2. Seeded role accounts login check + /me update
        loginAndGetBearer("cashier@pos.local", "Cashier@123");
        String vendorBearer = loginAndGetBearer("vendor@pos.local", "Vendor@123");
        String customerBearer = loginAndGetBearer("customer@pos.local", "Customer@123");

        mockMvc.perform(put("/api/v1/me")
                        .header("Authorization", customerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Updated Buyer " + id,
                                "phone", "9876543210"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Updated Buyer " + id))
                .andExpect(jsonPath("$.phone").value("9876543210"));

        // 3. Vendor store read/update + product status/detail/delete + staff put/delete
        mockMvc.perform(get("/api/v1/vendor/store").header("Authorization", vendorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("VND-001"));
        mockMvc.perform(patch("/api/v1/vendor/store")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", "9000011111"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("9000011111"));

        MvcResult staffRes = mockMvc.perform(post("/api/v1/vendor/staff")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Vendor Staff " + id,
                                "email", "vstaff_" + id + "@pos.local",
                                "phone", "9800011111",
                                "password", "Staff@123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long staffId = readJson(staffRes).get("id").asLong();

        mockMvc.perform(put("/api/v1/vendor/staff/" + staffId)
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fullName", "Edited Staff " + id, "active", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Edited Staff " + id));
        mockMvc.perform(delete("/api/v1/vendor/staff/" + staffId)
                        .header("Authorization", vendorBearer))
                .andExpect(status().isNoContent());

        MvcResult vpRes = mockMvc.perform(post("/api/v1/vendor/products")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Storefront Coffee " + id,
                                "sku", "SFC-" + id,
                                "barcode", "SFBC-" + id,
                                "price", 120.00,
                                "costPrice", 70.00,
                                "taxRatePercent", 5.00,
                                "stockQuantity", 15,
                                "lowStockThreshold", 3,
                                "active", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendorProductId = readJson(vpRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/vendor/products/" + vendorProductId).header("Authorization", vendorBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vendorProductId));
        mockMvc.perform(get("/api/v1/storefront/products/" + vendorProductId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("SFC-" + id));

        // Full edit via PUT and partial update via PATCH
        mockMvc.perform(put("/api/v1/vendor/products/" + vendorProductId)
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Storefront Coffee Edited " + id,
                                "sku", "SFC-" + id,
                                "barcode", "SFBC-" + id,
                                "price", 125.00,
                                "costPrice", 70.00,
                                "taxRatePercent", 5.00,
                                "stockQuantity", 18,
                                "lowStockThreshold", 3,
                                "active", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Storefront Coffee Edited " + id))
                .andExpect(jsonPath("$.stockQuantity").value(18));

        mockMvc.perform(patch("/api/v1/vendor/products/" + vendorProductId)
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("price", 120.00))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(120.0));

        // Deactivate via status toggle, confirm storefront hides inactive listing, then re-activate
        mockMvc.perform(patch("/api/v1/vendor/products/" + vendorProductId + "/status")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/v1/storefront/products/" + vendorProductId))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/vendor/products/" + vendorProductId + "/status")
                        .header("Authorization", vendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        // 4. Customer address + POST /checkout/orders with idempotent clientOrderId + buyer order routes
        MvcResult addrRes = mockMvc.perform(post("/api/v1/addresses")
                        .header("Authorization", customerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "recipientName", "Seed Buyer",
                                "phone", "9876543210",
                                "line1", "10 Market Road",
                                "city", "Bengaluru",
                                "state", "KA",
                                "postalCode", "560001",
                                "defaultAddress", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long addressId = readJson(addrRes).get("id").asLong();

        String clientOrderId = "cli-ord-" + id;
        Map<String, Object> checkoutBody = Map.of(
                "addressId", addressId,
                "paymentMethod", "UPI",
                "clientOrderId", clientOrderId,
                "items", List.of(Map.of("productId", vendorProductId, "quantity", 2))
        );

        MvcResult firstCheckout = mockMvc.perform(post("/api/v1/checkout/orders")
                        .header("Authorization", customerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkoutBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMethod").value("UPI"))
                .andExpect(jsonPath("$.clientOrderId").value(clientOrderId))
                .andReturn();
        JsonNode orderJson = readJson(firstCheckout);
        long orderId = orderJson.get("id").asLong();
        long fulfillmentId = orderJson.get("fulfillments").get(0).get("id").asLong();

        // Retry same clientOrderId returns existing order without duplicating
        MvcResult retryCheckout = mockMvc.perform(post("/api/v1/checkout/orders")
                        .header("Authorization", customerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkoutBody)))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(readJson(retryCheckout).get("id").asLong()).isEqualTo(orderId);

        mockMvc.perform(get("/api/v1/customer/orders").header("Authorization", customerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));
        mockMvc.perform(get("/api/v1/customer/orders/" + orderId).header("Authorization", customerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value(orderJson.get("orderNumber").asText()));

        // 5. Deliver fulfillment -> payout created -> Admin lists and views payout details
        for (Map<String, String> tr : List.of(
                Map.of("status", "PROCESSING"),
                Map.of("status", "SHIPPED", "carrier", "Delhivery", "trackingNumber", "DLV-" + id),
                Map.of("status", "DELIVERED")
        )) {
            mockMvc.perform(post("/api/v1/vendor/orders/" + fulfillmentId + "/transitions")
                            .header("Authorization", vendorBearer)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(tr)))
                    .andExpect(status().isOk());
        }

        MvcResult payoutsRes = apiGet("/admin/payouts?status=PENDING")
                .andExpect(status().isOk())
                .andReturn();
        long payoutId = readJson(payoutsRes).get(0).get("id").asLong();
        apiGet("/admin/payouts/" + payoutId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        // 6. Verified customer review + public GET /products/{id}/reviews
        mockMvc.perform(post("/api/v1/products/" + vendorProductId + "/reviews")
                        .header("Authorization", customerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rating", 4, "comment", "Smooth roast"))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/products/" + vendorProductId + "/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewCount").value(1))
                .andExpect(jsonPath("$.averageRating").value(4.0))
                .andExpect(jsonPath("$.reviews[0].comment").value("Smooth roast"));

        // 7. Payment initiation metadata + POS cash payment idempotency
        MvcResult payInitRes = apiPost("/payments/initiate", Map.of(
                        "orderId", orderId,
                        "method", "UPI",
                        "amount", 252.00
                ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.checkoutUrl").isNotEmpty())
                .andExpect(jsonPath("$.sdkToken").isNotEmpty())
                .andReturn();
        assertThat(readJson(payInitRes).get("paymentId").asLong()).isPositive();

        MvcResult saleRes = apiPost("/pos/sales", Map.of(
                "paymentMethod", "CASH",
                "items", List.of(Map.of("productId", 1, "quantity", 1))
        )).andExpect(status().isCreated()).andReturn();
        long posSaleId = readJson(saleRes).get("id").asLong();
        String cashKey = "cash-key-" + id;
        apiPost("/pos/sales/" + posSaleId + "/cash-payments", Map.of(
                "amountReceived", 10.00,
                "idempotencyKey", cashKey
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deduplicated").value(false));
        apiPost("/pos/sales/" + posSaleId + "/cash-payments", Map.of(
                "amountReceived", 10.00,
                "idempotencyKey", cashKey
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deduplicated").value(true));

        // 8. Vendor product soft-delete hides product from both vendor detail and storefront
        mockMvc.perform(delete("/api/v1/vendor/products/" + vendorProductId).header("Authorization", vendorBearer))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/vendor/products/" + vendorProductId).header("Authorization", vendorBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/storefront/products/" + vendorProductId))
                .andExpect(status().isNotFound());

        // 9. User & Vendor Account Deletion Request -> Super Admin Approval Workflow
        String delCustEmail = "delcust_" + id + "@example.com";
        MvcResult delCustReg = mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Delete User " + id,
                                "email", delCustEmail,
                                "phone", "95000" + id.substring(0, 5),
                                "password", "Cust@123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long delCustId = readJson(delCustReg).get("userId").asLong();
        apiPost("/admin/users/" + delCustId + "/decisions", Map.of("status", "APPROVED", "reason", "OK"))
                .andExpect(status().isOk());
        String delCustBearer = loginAndGetBearer(delCustEmail, "Cust@123");

        // Customer creates, checks, cancels, and re-creates deletion request
        mockMvc.perform(post("/api/v1/me/delete-request")
                        .header("Authorization", delCustBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Privacy preference\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(get("/api/v1/me/delete-request").header("Authorization", delCustBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(delete("/api/v1/me/delete-request").header("Authorization", delCustBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        MvcResult custDelReq = mockMvc.perform(post("/api/v1/me/delete-request")
                        .header("Authorization", delCustBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Closing account\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long custDelReqId = readJson(custDelReq).get("id").asLong();

        apiGet("/admin/deletion-requests?status=PENDING")
                .andExpect(status().isOk());
        apiGet("/admin/deletion-requests/" + custDelReqId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("CUSTOMER"));
        apiPost("/admin/deletion-requests/" + custDelReqId + "/decisions",
                        Map.of("status", "APPROVED", "reason", "Approved deletion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", delCustEmail,
                                "password", "Cust@123"
                        ))))
                .andExpect(status().isBadRequest());

        // Vendor deletion request & approval suspends store and removes products from storefront
        // Also verify vendor registration works without organizationName and with businessAddress/cityAndState aliases
        String delVendorEmail = "delvnd_" + id + "@example.com";
        MvcResult delVndReg = mockMvc.perform(post("/api/v1/vendors/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerName", "Del Vendor " + id,
                                "email", delVendorEmail,
                                "phone", "96000" + id.substring(0, 5),
                                "password", "Vendor@123",
                                "storeName", "Del Store " + id,
                                "businessCategory", "Store",
                                "cityAndState", "JSP, JH",
                                "businessAddress", "99 Exit Rd"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long delVendorId = readJson(delVndReg).get("userId").asLong();
        apiGet("/admin/vendors/" + delVendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Del Vendor " + id))
                .andExpect(jsonPath("$.category").value("Store"))
                .andExpect(jsonPath("$.businessAddress").value("99 Exit Rd, JSP, JH"))
                .andExpect(jsonPath("$.storeValue").value(0));
        apiPost("/admin/vendors/" + delVendorId + "/decisions", Map.of("status", "APPROVED", "reason", "OK"))
                .andExpect(status().isOk());
        String delVendorBearer = loginAndGetBearer(delVendorEmail, "Vendor@123");

        MvcResult delVndProd = mockMvc.perform(post("/api/v1/vendor/products")
                        .header("Authorization", delVendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Temp Item " + id,
                                "sku", "TMP-" + id,
                                "price", 50.00,
                                "stockQuantity", 5
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long tempProdId = readJson(delVndProd).get("id").asLong();
        apiGet("/admin/vendors/" + delVendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeValue").value(250.0))
                .andExpect(jsonPath("$.inventoryValue").value(250.0));

        MvcResult vndDelReq = mockMvc.perform(post("/api/v1/vendor/account/delete-request")
                        .header("Authorization", delVendorBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Closing business\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountType").value("VENDOR"))
                .andReturn();
        long vndDelReqId = readJson(vndDelReq).get("id").asLong();

        apiPost("/admin/deletion-requests/" + vndDelReqId + "/decisions",
                        Map.of("status", "APPROVED", "reason", "Store closed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(get("/api/v1/storefront/products/" + tempProdId))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", delVendorEmail,
                                "password", "Vendor@123"
                        ))))
                .andExpect(status().isBadRequest());
    }
}
