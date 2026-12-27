package com.pos.automation.auth;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserRoleAutomationTest extends BaseApiAutomationTest {

    @Test
    void usersAndRolesEndToEndAutomation() throws Exception {
        String id = uid();
        MvcResult roleRes = apiPost("/roles", Map.of(
                "name", "AUTO_ROLE_" + id,
                "description", "Automated role",
                "permissionIds", List.of(1, 2)
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long roleId = readJson(roleRes).get("id").asLong();

        apiGet("/permissions")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        apiGet("/roles/" + roleId + "/permissions")
                .andExpect(status().isOk());

        apiPut("/roles/" + roleId + "/permissions", Map.of("permissionIds", List.of(1, 2, 3)))
                .andExpect(status().isOk());

        MvcResult userRes = apiPost("/users", Map.of(
                "fullName", "Auto User " + id,
                "email", "autouser_" + id + "@pos.local",
                "phone", "999000" + id.substring(0, 4),
                "password", "Pass@123",
                "pin", "4321",
                "organizationId", 1,
                "roleIds", List.of(roleId),
                "storeIds", List.of(1)
        ))
                .andExpect(status().isCreated())
                .andReturn();
        long userId = readJson(userRes).get("id").asLong();

        apiGet("/users/" + userId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Auto User " + id));

        apiPatch("/users/" + userId + "/status", Map.of("active", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        apiPut("/users/" + userId + "/roles", Map.of("ids", List.of(1L)))
                .andExpect(status().isOk());

        apiPut("/users/" + userId + "/stores", Map.of("ids", List.of(1L)))
                .andExpect(status().isOk());

        apiPost("/users/" + userId + "/reset-pin", Map.of("newPin", "9876"))
                .andExpect(status().isOk());

        apiGet("/users/me/permissions")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        apiDelete("/users/" + userId).andExpect(status().isNoContent());
        apiDelete("/roles/" + roleId).andExpect(status().isNoContent());
    }
}
