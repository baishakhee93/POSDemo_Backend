package com.pos.unit.config;

import com.pos.config.*;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    @Test
    void posOpenApiConfiguresInfoAndBearerAuthScheme() {
        OpenApiConfig config = new OpenApiConfig();

        OpenAPI openApi = config.posOpenApi();

        assertThat(openApi.getInfo().getTitle()).isEqualTo("Multi-Store Offline-First Retail POS API");
        assertThat(openApi.getInfo().getVersion()).isEqualTo("1.0.0");
        assertThat(openApi.getComponents().getSecuritySchemes()).containsKey("bearerAuth");
    }
}
