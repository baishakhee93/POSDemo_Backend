package com.pos.automation.organization;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrgStoreDeviceAutomationTest extends BaseApiAutomationTest {

    @Test
    void organizationsStoresDevicesAndTerminalsFlow() throws Exception {
        String id = uid();
        MvcResult orgRes = apiPost("/organizations", Map.of(
                "name", "Org " + id,
                "taxIdGstin", "27AABCU9603R1ZM",
                "currencyCode", "INR"
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long orgId = readJson(orgRes).get("id").asLong();

        apiGet("/organizations/" + orgId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Org " + id));

        MvcResult storeRes = apiPost("/stores", Map.of(
                "organizationId", orgId,
                "code", "STR-" + id,
                "name", "Store " + id,
                "stateCode", "27"
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long storeId = readJson(storeRes).get("id").asLong();

        apiPatch("/stores/" + storeId + "/status", Map.of("status", "ACTIVE"))
                .andExpect(status().isOk());
        apiGet("/stores/" + storeId + "/users").andExpect(status().isOk());
        apiGet("/stores/" + storeId + "/summary")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.storeId").value(storeId));

        MvcResult devRes = apiPost("/devices/register", Map.of(
                "deviceUuid", "dev-" + id,
                "deviceName", "Counter Tab " + id,
                "platform", "ANDROID",
                "appVersion", "1.0.0",
                "storeId", storeId
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long deviceId = readJson(devRes).get("id").asLong();

        apiPost("/devices/" + deviceId + "/heartbeat", null).andExpect(status().isOk());
        apiPatch("/devices/" + deviceId + "/status", Map.of("active", true)).andExpect(status().isOk());

        MvcResult termRes = apiPost("/terminals", Map.of(
                "terminalCode", "TERM-" + id,
                "name", "Terminal " + id,
                "storeId", storeId,
                "deviceId", deviceId,
                "active", true
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long terminalId = readJson(termRes).get("id").asLong();

        apiGet("/terminals").andExpect(status().isOk());
        apiPut("/terminals/" + terminalId, Map.of(
                "terminalCode", "TERM-" + id,
                "name", "Terminal Updated " + id,
                "storeId", storeId,
                "deviceId", deviceId,
                "active", true
        )).andExpect(status().isOk());

        apiDelete("/devices/" + deviceId).andExpect(status().isNoContent());
    }
}
