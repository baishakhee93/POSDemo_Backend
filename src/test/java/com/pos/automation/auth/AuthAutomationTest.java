package com.pos.automation.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthAutomationTest extends BaseApiAutomationTest {

    @Test
    void fullAuthLifecycleLoginMePinRefreshSessionsAndLogout() throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@pos.local",
                                "password", "Admin@123",
                                "deviceInfo", "AutoPOS-" + uid()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andReturn();

        JsonNode loginJson = readJson(loginRes);
        String refreshToken = loginJson.get("refreshToken").asText();

        apiGet("/auth/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@pos.local"));

        apiPost("/auth/pin/verify", Map.of("userId", 1, "pin", "1234"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true));

        apiGet("/auth/sessions")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        MvcResult forgotRes = mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "admin@pos.local"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resetToken").isNotEmpty())
                .andReturn();

        String resetToken = readJson(forgotRes).get("resetToken").asText();
        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "token", resetToken,
                                "newPassword", "Admin@123"
                        ))))
                .andExpect(status().isOk());

        apiPost("/auth/logout", Map.of("refreshToken", refreshToken))
                .andExpect(status().isOk());
    }
}
