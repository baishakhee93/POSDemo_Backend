package com.pos.automation.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public abstract class BaseApiAutomationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    protected String adminBearerToken;

    @BeforeEach
    void initAuthToken() throws Exception {
        if (adminBearerToken == null) {
            adminBearerToken = loginAndGetBearer("admin@pos.local", "Admin@123");
        }
    }

    protected String loginAndGetBearer(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(
                java.util.Map.of("email", email, "password", password, "deviceInfo", "AutomationSuite")
        );
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return "Bearer " + json.get("accessToken").asText();
    }

    protected ResultActions apiGet(String path) throws Exception {
        return mockMvc.perform(get("/api/v1" + path)
                .header("Authorization", adminBearerToken));
    }

    protected ResultActions apiPost(String path, Object body) throws Exception {
        var req = post("/api/v1" + path).header("Authorization", adminBearerToken);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON)
                    .content(body instanceof String s ? s : objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(req);
    }

    protected ResultActions apiPut(String path, Object body) throws Exception {
        return mockMvc.perform(put("/api/v1" + path)
                .header("Authorization", adminBearerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body instanceof String s ? s : objectMapper.writeValueAsString(body)));
    }

    protected ResultActions apiPatch(String path, Object body) throws Exception {
        var req = patch("/api/v1" + path).header("Authorization", adminBearerToken);
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON)
                    .content(body instanceof String s ? s : objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(req);
    }

    protected ResultActions apiDelete(String path) throws Exception {
        return mockMvc.perform(delete("/api/v1" + path)
                .header("Authorization", adminBearerToken));
    }

    protected JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    protected String uid() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
