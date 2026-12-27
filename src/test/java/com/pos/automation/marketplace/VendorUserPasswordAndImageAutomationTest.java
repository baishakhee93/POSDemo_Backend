package com.pos.automation.marketplace;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VendorUserPasswordAndImageAutomationTest extends BaseApiAutomationTest {

    @Test
    void superAdminAndSelfPasswordManagementAndImagesWorkForVendorsAndUsers() throws Exception {
        String id = uid();
        String vendorEmail = "vnd_pw_" + id + "@example.com";
        String userEmail = "usr_pw_" + id + "@example.com";

        // 1. Register vendor and customer with initial passwords and image URLs
        MvcResult vendorReg = mockMvc.perform(post("/api/v1/vendors/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("ownerName", "Radhika " + id),
                                Map.entry("email", vendorEmail),
                                Map.entry("phone", "91000" + id.substring(0, 5)),
                                Map.entry("password", "VendorInit@123"),
                                Map.entry("storeName", "Radhika Mart " + id),
                                Map.entry("businessCategory", "Grocery"),
                                Map.entry("storeValue", "75000"),
                                Map.entry("businessAddress", "42 Station Rd"),
                                Map.entry("imageUrl", "https://cdn.example.com/vendor-init.png")
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long vendorId = readJson(vendorReg).get("userId").asLong();

        MvcResult userReg = mockMvc.perform(post("/api/v1/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Buyer " + id,
                                "email", userEmail,
                                "phone", "92000" + id.substring(0, 5),
                                "password", "BuyerInit@123",
                                "imageUrl", "https://cdn.example.com/buyer-init.png"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        long userId = readJson(userReg).get("userId").asLong();

        // 2. Super Admin views vendor detail and sees password + all store fields + imageUrl
        apiGet("/admin/vendors/" + vendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Radhika " + id))
                .andExpect(jsonPath("$.category").value("Grocery"))
                .andExpect(jsonPath("$.businessAddress").value("42 Station Rd"))
                .andExpect(jsonPath("$.storeValue").value(75000))
                .andExpect(jsonPath("$.password").value("VendorInit@123"))
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/vendor-init.png"))
                .andExpect(jsonPath("$.storeImageUrl").value("https://cdn.example.com/vendor-init.png"));

        // Approve both accounts
        apiPost("/admin/vendors/" + vendorId + "/decisions", Map.of("status", "APPROVED", "reason", "OK"))
                .andExpect(status().isOk());
        apiPost("/admin/users/" + userId + "/decisions", Map.of("status", "APPROVED", "reason", "OK"))
                .andExpect(status().isOk());

        // 3. Super Admin changes vendor password and user password
        apiPut("/admin/vendors/" + vendorId + "/password", Map.of("newPassword", "AdminSetVnd@456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").value("AdminSetVnd@456"));

        apiGet("/admin/vendors/" + vendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").value("AdminSetVnd@456"));

        apiPut("/admin/users/" + userId + "/password", Map.of("newPassword", "AdminSetUsr@456"))
                .andExpect(status().isOk());

        // 4. Vendor and User login with Super Admin-set passwords, then change their own passwords
        String vendorToken = loginAndGetBearer(vendorEmail, "AdminSetVnd@456");
        String userToken = loginAndGetBearer(userEmail, "AdminSetUsr@456");

        mockMvc.perform(post("/api/v1/vendor/change-password")
                        .header("Authorization", vendorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "AdminSetVnd@456",
                                "newPassword", "VendorSelf@789"
                        ))))
                .andExpect(status().isOk());

        // Super Admin vendor detail reflects the vendor's new self-changed password
        apiGet("/admin/vendors/" + vendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").value("VendorSelf@789"));

        vendorToken = loginAndGetBearer(vendorEmail, "VendorSelf@789");

        mockMvc.perform(post("/api/v1/me/password")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentPassword", "AdminSetUsr@456",
                                "newPassword", "UserSelf@789"
                        ))))
                .andExpect(status().isOk());

        userToken = loginAndGetBearer(userEmail, "UserSelf@789");

        // 5. Image upload and URL update for vendor and user
        MockMultipartFile vendorPhoto = new MockMultipartFile("file", "store-logo.png", "image/png", new byte[]{1, 2, 3, 4});
        MvcResult vndImgRes = mockMvc.perform(multipart("/api/v1/vendor/store/image")
                        .file(vendorPhoto)
                        .header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").isNotEmpty())
                .andReturn();
        String vendorImageUrl = readJson(vndImgRes).get("imageUrl").asText();

        mockMvc.perform(get(vendorImageUrl)).andExpect(status().isOk());

        apiGet("/admin/vendors/" + vendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(vendorImageUrl))
                .andExpect(jsonPath("$.storeImageUrl").value(vendorImageUrl));

        MockMultipartFile userPhoto = new MockMultipartFile("image", "avatar.png", "image/png", new byte[]{5, 6, 7, 8});
        MvcResult usrImgRes = mockMvc.perform(multipart("/api/v1/me/image")
                        .file(userPhoto)
                        .header("Authorization", userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").isNotEmpty())
                .andReturn();
        String userImageUrl = readJson(usrImgRes).get("imageUrl").asText();

        mockMvc.perform(get(userImageUrl)).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/me").header("Authorization", userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(userImageUrl));

        // 6. Super Admin can also update vendor/user image URL and non-super-admin cannot call /users/{id}/password
        mockMvc.perform(put("/api/v1/users/" + userId + "/password")
                        .header("Authorization", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPassword\":\"Forbidden@123\"}"))
                .andExpect(status().isForbidden());

        apiPatch("/admin/users/" + userId + "/image", Map.of("imageUrl", "https://cdn.example.com/admin-set-user.png"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("https://cdn.example.com/admin-set-user.png"));

        // 7. Vendor adds products via BOTH /api/v1/products and /api/v1/vendor/products and retrieves them everywhere
        MvcResult viaGeneralRes = mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", vendorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Vendor General Prod " + id,
                                "sku", "VGP-" + id,
                                "price", 150.00,
                                "stockQuantity", 12,
                                "active", true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.storeId").isNumber())
                .andReturn();
        long generalProdId = readJson(viaGeneralRes).get("id").asLong();

        MvcResult viaVendorRes = mockMvc.perform(post("/api/v1/vendor/products")
                        .header("Authorization", vendorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Vendor Scoped Prod " + id,
                                "sku", "VSP-" + id,
                                "price", 200.00,
                                "stockQuantity", 8,
                                "imageUrl", "/api/v1/files/1",
                                "active", true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageUrls").value("http://localhost/api/v1/files/1"))
                .andExpect(jsonPath("$.imageUrl").value("http://localhost/api/v1/files/1"))
                .andReturn();
        long vendorProdId = readJson(viaVendorRes).get("id").asLong();

        mockMvc.perform(get("/api/v1/vendor/products").header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id==" + generalProdId + ")].sku").value("VGP-" + id))
                .andExpect(jsonPath("$[?(@.id==" + generalProdId + ")].vendorId").value((int) vendorId))
                .andExpect(jsonPath("$[?(@.id==" + generalProdId + ")].storeName").value("Radhika Mart " + id))
                .andExpect(jsonPath("$[?(@.id==" + vendorProdId + ")].sku").value("VSP-" + id))
                .andExpect(jsonPath("$[?(@.id==" + vendorProdId + ")].vendorName").value("Radhika " + id));

        mockMvc.perform(get("/api/v1/vendor/products/search").param("q", "Scoped").header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(vendorProdId));

        mockMvc.perform(get("/api/v1/products").header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id==" + generalProdId + ")].sku").value("VGP-" + id))
                .andExpect(jsonPath("$.content[?(@.id==" + vendorProdId + ")].sku").value("VSP-" + id));

        mockMvc.perform(get("/api/v1/products/" + generalProdId).header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("VGP-" + id));
        mockMvc.perform(get("/api/v1/products/" + vendorProdId).header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("VSP-" + id));

        mockMvc.perform(get("/api/v1/storefront/products/" + generalProdId)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/storefront/products/" + vendorProdId)).andExpect(status().isOk());

        // Edit via PATCH/PUT on both /api/v1/products and /api/v1/vendor/products (including partial PUT)
        mockMvc.perform(patch("/api/v1/products/" + generalProdId)
                        .header("Authorization", vendorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("price", 165.00, "stock", 15))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(165.0))
                .andExpect(jsonPath("$.stockQuantity").value(15));

        mockMvc.perform(put("/api/v1/vendor/products/" + vendorProdId)
                        .header("Authorization", vendorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Vendor Scoped Edited " + id,
                                "price", 215.00,
                                "category", 1,
                                "description", "Vendor chilled beverage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Vendor Scoped Edited " + id))
                .andExpect(jsonPath("$.price").value(215.0))
                .andExpect(jsonPath("$.categoryId").value(1))
                .andExpect(jsonPath("$.categoryName").value("Beverages"))
                .andExpect(jsonPath("$.description").value("Vendor chilled beverage"));

        // PUT /api/v1/products/{id} without categoryId/description must preserve existing category & description
        mockMvc.perform(put("/api/v1/products/" + vendorProdId)
                        .header("Authorization", vendorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Vendor Scoped Edited " + id,
                                "sku", "VSP-" + id,
                                "price", 220.00,
                                "stockQuantity", 8))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(220.0))
                .andExpect(jsonPath("$.categoryId").value(1))
                .andExpect(jsonPath("$.categoryName").value("Beverages"))
                .andExpect(jsonPath("$.description").value("Vendor chilled beverage"));

        // Attach/upload product image under /api/v1/vendor/products/{id}/image
        MockMultipartFile prodImg = new MockMultipartFile("image", "prod.png", "image/png", new byte[]{9, 8, 7});
        mockMvc.perform(multipart("/api/v1/vendor/products/" + vendorProdId + "/image")
                        .file(prodImg)
                        .header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrls").isNotEmpty());

        // Delete via both /api/v1/products/{id} and /api/v1/vendor/products/{id} hides from all endpoints
        mockMvc.perform(delete("/api/v1/products/" + generalProdId).header("Authorization", vendorToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/products/" + generalProdId).header("Authorization", vendorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/vendor/products/" + generalProdId).header("Authorization", vendorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/storefront/products/" + generalProdId))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/vendor/products/" + vendorProdId).header("Authorization", vendorToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/products/" + vendorProdId).header("Authorization", vendorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/vendor/products").header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        // Vendor cannot see or edit platform products created by admin via /products/{id}
        MvcResult adminProd = apiPost("/products", Map.of(
                "name", "Platform Only " + id,
                "sku", "PLT-" + id,
                "price", 99.00,
                "stockQuantity", 5
        )).andExpect(status().isCreated()).andReturn();
        long adminProdId = readJson(adminProd).get("id").asLong();

        mockMvc.perform(get("/api/v1/products/" + adminProdId).header("Authorization", vendorToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/products/" + adminProdId).header("Authorization", vendorToken))
                .andExpect(status().isNotFound());

        // Super Admin adds, lists, edits, and deletes a product for this vendor under /admin/vendors/{id}/products
        MvcResult adminVndProd = apiPost("/admin/vendors/" + vendorId + "/products", Map.of(
                "name", "Admin For Vendor " + id,
                "sku", "AFV-" + id,
                "price", 310.00,
                "stockQuantity", 20,
                "active", true
        ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendorId").value((int) vendorId))
                .andExpect(jsonPath("$.storeName").value("Radhika Mart " + id))
                .andReturn();
        long adminVndProdId = readJson(adminVndProd).get("id").asLong();

        apiGet("/admin/vendors/" + vendorId + "/products")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(adminVndProdId));

        apiGet("/products?vendorId=" + vendorId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(adminVndProdId));

        apiPut("/admin/vendors/" + vendorId + "/products/" + adminVndProdId, Map.of("price", 325.00))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(325.0));

        mockMvc.perform(get("/api/v1/vendor/products/" + adminVndProdId).header("Authorization", vendorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(325.0));

        apiDelete("/admin/vendors/" + vendorId + "/products/" + adminVndProdId)
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/vendor/products/" + adminVndProdId).header("Authorization", vendorToken))
                .andExpect(status().isNotFound());
    }
}
