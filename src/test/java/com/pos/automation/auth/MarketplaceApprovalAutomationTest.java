package com.pos.automation.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MarketplaceApprovalAutomationTest extends BaseApiAutomationTest {

    @Test
    void registrationApprovalMultiVendorCheckoutFulfillmentAndSettlement() throws Exception {
        String customerEmail = "buyer-" + uid() + "@example.com";
        MvcResult customerResult = mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Marketplace Buyer",
                                "email", customerEmail,
                                "phone", "555-0101",
                                "password", "Buyer@123"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long customerId = readJson(customerResult).get("userId").asLong();
        String customerToken = loginAndGetBearer(customerEmail, "Buyer@123");

        mockMvc.perform(get("/api/v1/me").header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("PENDING"));
        mockMvc.perform(post("/api/v1/addresses").header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(address())))
                .andExpect(status().isBadRequest());

        apiPost("/admin/users/" + customerId + "/decisions", Map.of("status", "APPROVED", "reason", "Verified"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        MvcResult notifications = mockMvc.perform(get("/api/v1/notifications").header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Account approved"))
                .andReturn();
        long notificationId = readJson(notifications).get(0).get("id").asLong();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch(
                        "/api/v1/notifications/" + notificationId)
                        .header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.readFlag").value(true));

        MvcResult addressResult = mockMvc.perform(post("/api/v1/addresses")
                        .header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(address())))
                .andExpect(status().isCreated())
                .andReturn();
        long addressId = readJson(addressResult).get("id").asLong();

        Vendor productA = registerVendor("Store A " + uid());
        Vendor productB = registerVendor("Store B " + uid());
        approveVendor(productA.userId());
        approveVendor(productB.userId());
        String vendorTokenA = loginAndGetBearer(productA.email(), "Vendor@123");
        String vendorTokenB = loginAndGetBearer(productB.email(), "Vendor@123");
        long productIdA = createVendorProduct(vendorTokenA, "VendorItemA-" + uid(), "VNA-" + uid());
        long productIdB = createVendorProduct(vendorTokenB, "VendorItemB-" + uid(), "VNB-" + uid());

        mockMvc.perform(post("/api/v1/cart/items").header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("productId", productIdA, "quantity", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));

        Map<String, Object> checkout = Map.of(
                "addressId", addressId,
                "items", List.of(
                        Map.of("productId", productIdA, "quantity", 1),
                        Map.of("productId", productIdB, "quantity", 2)
                )
        );
        mockMvc.perform(post("/api/v1/checkout/quote").header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkout)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendorCount").value(2));

        MvcResult orderResult = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(checkout)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fulfillments.length()").value(2))
                .andReturn();
        JsonNode order = readJson(orderResult);
        long orderId = order.get("id").asLong();
        long fulfillmentId = order.get("fulfillments").get(0).get("id").asLong();
        long secondFulfillmentId = order.get("fulfillments").get(1).get("id").asLong();

        mockMvc.perform(get("/api/v1/orders/" + orderId + "/tracking").header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fulfillments.length()").value(2));
        mockMvc.perform(get("/api/v1/orders").header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(orderId));
        mockMvc.perform(get("/api/v1/admin/dashboard").header("Authorization", customerToken))
                .andExpect(status().isForbidden());

        MvcResult vendorOrders = mockMvc.perform(get("/api/v1/vendor/orders").header("Authorization", vendorTokenA))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode vendorOrdersJson = readJson(vendorOrders);
        long scopedFulfillmentId = vendorOrdersJson.get(0).get("id").asLong();
        org.junit.jupiter.api.Assertions.assertEquals(fulfillmentId, scopedFulfillmentId);

        apiPostAs(vendorTokenA, "/vendor/orders/" + fulfillmentId + "/transitions", Map.of("status", "PROCESSING"))
                .andExpect(status().isOk());
        apiPostAs(vendorTokenA, "/vendor/orders/" + fulfillmentId + "/transitions",
                        Map.of("status", "SHIPPED", "carrier", "Local", "trackingNumber", "TRACK-123"))
                .andExpect(status().isOk());
        apiPostAs(vendorTokenA, "/vendor/orders/" + fulfillmentId + "/transitions", Map.of("status", "DELIVERED"))
                .andExpect(status().isOk());
        apiPostAs(vendorTokenB, "/vendor/orders/" + secondFulfillmentId + "/transitions", Map.of("status", "PROCESSING"))
                .andExpect(status().isOk());
        apiPostAs(vendorTokenB, "/vendor/orders/" + secondFulfillmentId + "/transitions",
                        Map.of("status", "SHIPPED", "carrier", "Local", "trackingNumber", "TRACK-456"))
                .andExpect(status().isOk());
        apiPostAs(vendorTokenB, "/vendor/orders/" + secondFulfillmentId + "/transitions", Map.of("status", "DELIVERED"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/vendor/payouts").header("Authorization", vendorTokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        MvcResult returnResult = apiPostAs(customerToken, "/orders/" + orderId + "/returns", Map.of(
                "items", List.of(Map.of("productId", productIdA, "quantity", 1)),
                "reason", "Damaged"
        )).andExpect(status().isCreated())
                .andExpect(jsonPath("$.refundAmount").value(10.50))
                .andReturn();
        long returnId = readJson(returnResult).get("id").asLong();
        mockMvc.perform(get("/api/v1/returns/" + returnId).header("Authorization", customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId));

        mockMvc.perform(post("/api/v1/products/" + productIdA + "/reviews").header("Authorization", customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rating", 5, "comment", "Good"))))
                .andExpect(status().isCreated());
    }

    private Vendor registerVendor(String storeName) throws Exception {
        String email = "vendor-" + uid() + "@example.com";
        MvcResult response = mockMvc.perform(post("/api/v1/vendors/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "ownerName", "Vendor Owner",
                                "email", email,
                                "phone", "555-0202",
                                "password", "Vendor@123",
                                "organizationName", "Organization " + storeName,
                                "storeName", storeName,
                                "address", "10 Market Street",
                                "stateCode", "27"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        return new Vendor(readJson(response).get("userId").asLong(), email);
    }

    private void approveVendor(long userId) throws Exception {
        apiPost("/admin/vendors/" + userId + "/decisions", Map.of("status", "APPROVED", "reason", "Verified"))
                .andExpect(status().isOk());
    }

    private long createVendorProduct(String token, String name, String sku) throws Exception {
        MvcResult response = apiPostAs(token, "/vendor/products", Map.of(
                "name", name,
                "sku", sku,
                "price", 10.00,
                "taxRatePercent", 5.00,
                "stockQuantity", 10
        )).andExpect(status().isCreated()).andReturn();
        return readJson(response).get("id").asLong();
    }

    private org.springframework.test.web.servlet.ResultActions apiPostAs(String token, String path, Object body) throws Exception {
        return mockMvc.perform(post("/api/v1" + path)
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private Map<String, Object> address() {
        return Map.of(
                "recipientName", "Marketplace Buyer",
                "phone", "555-0101",
                "line1", "1 Customer Road",
                "city", "Mumbai",
                "state", "Maharashtra",
                "postalCode", "400001",
                "defaultAddress", true
        );
    }

    private record Vendor(long userId, String email) {}

    @Test
    void customerRegisterWithMultipleAliasesAndSoftDeletedEmailWorks() throws Exception {
        String email = "baishakhee-" + uid() + "@test.com";
        Map<String, Object> body = Map.of(
                "name", "Baishakhee",
                "email", email,
                "password", "1234567890@#",
                "phone", "48555577888",
                "address", "jharkhand",
                "location", "Jharkhand",
                "logoUrl", "C:\\Users\\Baishakhee Mardi\\Documents\\7DA64DB_file1772098168416_03f1c0d8.jpg",
                "imageUrl", "C:\\Users\\Baishakhee Mardi\\Documents\\7DA64DB_file1772098168416_03f1c0d8.jpg",
                "avatarUrl", "C:\\Users\\Baishakhee Mardi\\Documents\\7DA64DB_file1772098168416_03f1c0d8.jpg"
        );
        MvcResult first = mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        long userId = readJson(first).get("userId").asLong();

        // Soft delete and re-register same email should not return 500
        apiDelete("/admin/users/" + userId).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated());

        // Vendor registration with multiple alias keys (name, storeName, address, location, logoUrl, imageUrl, avatarUrl)
        String vendorEmail = "baishakhee-vendor-" + uid() + "@test.com";
        Map<String, Object> vendorBody = Map.of(
                "name", "Baishakhee Vendor",
                "storeName", "Jharkhand Mart",
                "email", vendorEmail,
                "password", "1234567890@#",
                "phone", "48555577888",
                "address", "jharkhand",
                "location", "Jharkhand",
                "logoUrl", "C:\\Users\\Baishakhee Mardi\\Documents\\sample.jpg",
                "imageUrl", "C:\\Users\\Baishakhee Mardi\\Documents\\sample.jpg",
                "avatarUrl", "C:\\Users\\Baishakhee Mardi\\Documents\\sample.jpg"
        );
        mockMvc.perform(post("/api/v1/vendors/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(vendorBody)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }
}
