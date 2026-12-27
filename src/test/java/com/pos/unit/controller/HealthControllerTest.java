package com.pos.unit.controller;

import com.pos.controller.*;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HealthControllerTest {

    private final HealthController controller = new HealthController("1.2.0", "1.1.0");

    @Test
    void healthVersionConfigAndUpdateCheckWork() {
        assertThat(controller.health()).containsEntry("status", "UP");
        assertThat(controller.version()).containsEntry("version", "1.2.0");
        assertThat(controller.appConfig()).containsEntry("offlineSyncEnabled", true);
        assertThat(controller.updateCheck("1.0.0")).containsEntry("updateRequired", true);
        assertThat(controller.updateCheck("1.2.0")).containsEntry("updateRequired", false);
        assertThat(controller.maintenanceStatus()).containsEntry("maintenanceMode", false);
    }
}
