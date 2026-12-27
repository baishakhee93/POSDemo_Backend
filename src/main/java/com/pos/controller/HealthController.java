package com.pos.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Health & Version", description = "System health, version, app config, update check, and maintenance status")
public class HealthController {

    private final String appVersion;
    private final String minSupportedVersion;

    public HealthController(
            @Value("${pos.app-version:1.0.0}") String appVersion,
            @Value("${pos.min-supported-app-version:1.0.0}") String minSupportedVersion
    ) {
        this.appVersion = appVersion;
        this.minSupportedVersion = minSupportedVersion;
    }

    @GetMapping("/health")
    @Operation(summary = "Service health check")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "timestamp", Instant.now());
    }

    @GetMapping("/version")
    @Operation(summary = "API version info")
    public Map<String, Object> version() {
        return Map.of("version", appVersion, "minSupportedClientVersion", minSupportedVersion);
    }

    @GetMapping("/app/config")
    @Operation(summary = "Client app bootstrap configuration")
    public Map<String, Object> appConfig() {
        return Map.of(
                "offlineSyncEnabled", true,
                "gstEnabled", true,
                "supportedPaymentMethods", new String[]{"CASH", "UPI", "PAYTM", "CARD", "SPLIT"},
                "apiVersion", appVersion
        );
    }

    @GetMapping("/app/update-check")
    @Operation(summary = "Check if POS client app requires an update")
    public Map<String, Object> updateCheck(@RequestParam(defaultValue = "1.0.0") String clientVersion) {
        boolean updateRequired = clientVersion.compareTo(minSupportedVersion) < 0;
        return Map.of(
                "clientVersion", clientVersion,
                "latestVersion", appVersion,
                "minSupportedVersion", minSupportedVersion,
                "updateRequired", updateRequired
        );
    }

    @GetMapping("/app/maintenance-status")
    @Operation(summary = "Maintenance window status")
    public Map<String, Object> maintenanceStatus() {
        return Map.of("maintenanceMode", false, "message", "All POS services operational");
    }
}
