package com.pos.automation.platform;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LoyaltySubscriptionFileHealthAutomationTest extends BaseApiAutomationTest {

    @Test
    void loyaltySubscriptionsNotificationsFilesAndHealthAutomation() throws Exception {
        String id = uid();

        // Loyalty
        apiGet("/loyalty/programs").andExpect(status().isOk());
        apiPost("/loyalty/earn", Map.of("customerId", 1, "points", 30, "reference", "AUTO-" + id))
                .andExpect(status().isOk());
        apiPost("/loyalty/redeem", Map.of("customerId", 1, "points", 10, "reference", "AUTO-R-" + id))
                .andExpect(status().isOk());
        apiGet("/loyalty/customers/1/balance").andExpect(status().isOk());
        apiGet("/loyalty/transactions?customerId=1").andExpect(status().isOk());

        // Subscriptions
        MvcResult planRes = apiPost("/plans", Map.of(
                "name", "Plan-" + id,
                "monthlyPrice", 49.00,
                "maxStores", 5,
                "maxTerminals", 10,
                "active", true
        )).andExpect(status().isCreated()).andReturn();
        long planId = readJson(planRes).get("id").asLong();

        MvcResult subRes = apiPost("/subscriptions", Map.of("organizationId", 1, "planId", planId))
                .andExpect(status().isCreated()).andReturn();
        long subId = readJson(subRes).get("id").asLong();

        apiGet("/subscriptions/current").andExpect(status().isOk());
        apiGet("/subscriptions/" + subId + "/invoices").andExpect(status().isOk());
        apiPost("/subscriptions/" + subId + "/cancel", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Notifications
        apiGet("/notifications").andExpect(status().isOk());
        apiGet("/notifications/unread-count").andExpect(status().isOk());
        apiPost("/notifications/device-token", Map.of("platform", "ANDROID", "token", "fcm-" + id))
                .andExpect(status().isCreated());
        apiGet("/notifications/preferences").andExpect(status().isOk());
        apiPut("/notifications/preferences", Map.of(
                "lowStockAlerts", true,
                "dailySalesSummary", true,
                "pushEnabled", true,
                "emailEnabled", false
        )).andExpect(status().isOk());

        // Files
        MockMultipartFile file = new MockMultipartFile("file", "receipt.txt", "text/plain", "POS Receipt".getBytes());
        MvcResult fileRes = mockMvc.perform(multipart("/api/v1/files/upload")
                        .file(file)
                        .header("Authorization", adminBearerToken))
                .andExpect(status().isCreated())
                .andReturn();
        long fileId = readJson(fileRes).get("id").asLong();

        apiGet("/files/" + fileId)
                .andExpect(status().isOk())
                .andExpect(content().string("POS Receipt"));
        apiDelete("/files/" + fileId).andExpect(status().isNoContent());

        // Public Health & Version
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/api/v1/version")).andExpect(status().isOk()).andExpect(jsonPath("$.version").isNotEmpty());
        mockMvc.perform(get("/api/v1/app/config")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/app/update-check?clientVersion=0.9.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updateRequired").value(true));
        mockMvc.perform(get("/api/v1/app/maintenance-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maintenanceMode").value(false));
    }
}
