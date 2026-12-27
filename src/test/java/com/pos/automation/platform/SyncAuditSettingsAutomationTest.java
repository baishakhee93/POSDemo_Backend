package com.pos.automation.platform;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SyncAuditSettingsAutomationTest extends BaseApiAutomationTest {

    @Test
    void offlineSyncIdempotencyConflictResolutionAuditAndSettings() throws Exception {
        String id = uid();
        apiGet("/sync/bootstrap")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cursor").isNotEmpty());

        String cashOrderId = "offline-cash-" + id;
        String onlineOrderId = "offline-upi-" + id;

        MvcResult pushRes = apiPost("/sync/push", Map.of(
                "deviceId", 1,
                "sales", List.of(
                        Map.of("clientOrderId", cashOrderId, "order", Map.of(
                                "cashierName", "OfflineCashier",
                                "paymentMethod", "CASH",
                                "amountTendered", 20.00,
                                "items", List.of(Map.of("productId", 1, "quantity", 1))
                        )),
                        Map.of("clientOrderId", onlineOrderId, "order", Map.of(
                                "cashierName", "OfflineCashier",
                                "paymentMethod", "UPI",
                                "amountTendered", 20.00,
                                "items", List.of(Map.of("productId", 1, "quantity", 1))
                        ))
                )
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledged[0].status").value("SYNCED"))
                .andExpect(jsonPath("$.conflicts[0].clientOrderId").value(onlineOrderId))
                .andReturn();

        long conflictId = readJson(pushRes).get("conflicts").get(0).get("conflictId").asLong();

        // Retry same clientOrderId -> ALREADY_SYNCED (idempotent)
        apiPost("/sync/push", Map.of(
                "deviceId", 1,
                "sales", List.of(Map.of("clientOrderId", cashOrderId, "order", Map.of(
                        "cashierName", "OfflineCashier",
                        "paymentMethod", "CASH",
                        "amountTendered", 20.00,
                        "items", List.of(Map.of("productId", 1, "quantity", 1))
                )))
        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acknowledged[0].status").value("ALREADY_SYNCED"));

        apiGet("/sync/pull").andExpect(status().isOk());
        apiGet("/sync/status?deviceId=1").andExpect(status().isOk());
        apiGet("/sync/conflicts").andExpect(status().isOk());
        apiPost("/sync/conflicts/" + conflictId + "/resolve", Map.of("resolution", "RETRY_ONLINE_VERIFY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        apiGet("/sync/checkpoint?deviceId=1").andExpect(status().isOk());

        // Audit Logs
        apiGet("/audit-logs").andExpect(status().isOk());
        apiGet("/audit-logs/export").andExpect(status().isOk());

        // Settings
        apiPut("/settings", Map.of("currencyCode", "INR", "currencySymbol", "₹")).andExpect(status().isOk());
        apiGet("/settings/currency").andExpect(jsonPath("$.currencyCode").value("INR"));
        apiPut("/settings/store/1", Map.of("printerWidth", "80mm")).andExpect(status().isOk());
        apiGet("/settings/store/1").andExpect(jsonPath("$.printerWidth").value("80mm"));
        apiGet("/settings/features").andExpect(status().isOk());
    }
}
