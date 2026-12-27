package com.pos.controller;

import com.pos.entity.AppSetting;
import com.pos.repository.AppSettingRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/settings")
@Tag(name = "Application Settings", description = "Global, store, currency, receipt, payment, and feature flags")
public class SettingsController {

    private final AppSettingRepository settingRepository;

    public SettingsController(AppSettingRepository settingRepository) {
        this.settingRepository = settingRepository;
    }

    @GetMapping
    @Operation(summary = "Get global application settings")
    public Map<String, String> getGlobal() {
        return getScope("GLOBAL");
    }

    @PutMapping
    @Transactional
    @Operation(summary = "Update global application settings")
    public Map<String, String> updateGlobal(@RequestBody Map<String, String> values) {
        return upsertScope("GLOBAL", values);
    }

    @GetMapping("/store/{id}")
    @Operation(summary = "Get store-specific settings")
    public Map<String, String> getStore(@PathVariable Long id) {
        return getScope("STORE_" + id);
    }

    @PutMapping("/store/{id}")
    @Transactional
    @Operation(summary = "Update store-specific settings")
    public Map<String, String> updateStore(@PathVariable Long id, @RequestBody Map<String, String> values) {
        return upsertScope("STORE_" + id, values);
    }

    @GetMapping("/currency")
    @Operation(summary = "Get currency settings")
    public Map<String, String> currency() {
        Map<String, String> map = getScope("GLOBAL");
        return Map.of(
                "currencyCode", map.getOrDefault("currencyCode", "INR"),
                "currencySymbol", map.getOrDefault("currencySymbol", "₹")
        );
    }

    @GetMapping("/receipt")
    @Operation(summary = "Get receipt settings")
    public Map<String, String> getReceipt() {
        return getScope("RECEIPT");
    }

    @PutMapping("/receipt")
    @Transactional
    @Operation(summary = "Update receipt settings")
    public Map<String, String> updateReceipt(@RequestBody Map<String, String> values) {
        return upsertScope("RECEIPT", values);
    }

    @GetMapping("/payment")
    @Operation(summary = "Get payment settings")
    public Map<String, String> getPayment() {
        return getScope("PAYMENT");
    }

    @PutMapping("/payment")
    @Transactional
    @Operation(summary = "Update payment settings")
    public Map<String, String> updatePayment(@RequestBody Map<String, String> values) {
        return upsertScope("PAYMENT", values);
    }

    @GetMapping("/features")
    @Operation(summary = "Get feature flags")
    public Map<String, String> features() {
        Map<String, String> map = getScope("FEATURES");
        if (map.isEmpty()) {
            return Map.of("offlineMode", "true", "loyaltyEnabled", "true", "gstEnabled", "true");
        }
        return map;
    }

    private Map<String, String> getScope(String scope) {
        Map<String, String> result = new LinkedHashMap<>();
        for (AppSetting s : settingRepository.findAllByScopeKey(scope)) {
            result.put(s.getSettingKey(), s.getSettingValue());
        }
        return result;
    }

    private Map<String, String> upsertScope(String scope, Map<String, String> values) {
        values.forEach((k, v) -> {
            AppSetting setting = settingRepository.findByScopeKeyAndSettingKey(scope, k).orElseGet(AppSetting::new);
            setting.setScopeKey(scope);
            setting.setSettingKey(k);
            setting.setSettingValue(v);
            settingRepository.save(setting);
        });
        return getScope(scope);
    }
}
