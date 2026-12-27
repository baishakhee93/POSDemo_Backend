package com.pos.automation.catalog;

import com.pos.automation.support.BaseApiAutomationTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CategoryBrandAutomationTest extends BaseApiAutomationTest {

    @Test
    void categoriesTreeAndBrandsCrudAutomation() throws Exception {
        String id = uid();
        MvcResult catRes = apiPost("/categories", Map.of("name", "Cat-" + id, "description", "Auto category"))
                .andExpect(status().isCreated())
                .andReturn();
        long catId = readJson(catRes).get("id").asLong();

        apiGet("/categories/" + catId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cat-" + id));

        apiPut("/categories/" + catId, Map.of("name", "CatUpd-" + id, "description", "Updated"))
                .andExpect(status().isOk());

        apiGet("/categories/tree")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        apiDelete("/categories/" + catId).andExpect(status().isNoContent());

        MvcResult brandRes = apiPost("/brands", Map.of("name", "Brand-" + id, "description", "Desc", "active", true))
                .andExpect(status().isCreated())
                .andReturn();
        long brandId = readJson(brandRes).get("id").asLong();

        apiGet("/brands").andExpect(status().isOk());
        apiPut("/brands/" + brandId, Map.of("name", "BrandUpd-" + id, "description", "Updated", "active", true))
                .andExpect(status().isOk());
        apiDelete("/brands/" + brandId).andExpect(status().isNoContent());

        // Public catalog reads stay accessible without auth; writes require authentication (401, not silent 403)
        mockMvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/categories/tree")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/brands")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/categories")
                        .contentType("application/json")
                        .content("{\"name\":\"UnauthCat\"}"))
                .andExpect(status().isUnauthorized());

        apiPost("/categories/bulk", List.of(
                Map.of("name", "Bulk1-" + id, "description", "Batch 1"),
                Map.of("name", "Bulk2-" + id, "description", "Batch 2")
        ))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdCount").value(2));
    }
}
