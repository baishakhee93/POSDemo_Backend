package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.AppSetting;
import com.pos.repository.AppSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SettingsControllerTest {

    @Mock private AppSettingRepository settingRepository;
    @InjectMocks private SettingsController controller;

    @Test
    void updateGlobalCurrencyAndDefaultFeaturesWork() {
        AppSetting s = new AppSetting();
        s.setScopeKey("GLOBAL");
        s.setSettingKey("currencyCode");
        s.setSettingValue("INR");

        when(settingRepository.findByScopeKeyAndSettingKey("GLOBAL", "currencyCode")).thenReturn(Optional.empty());
        when(settingRepository.findAllByScopeKey("GLOBAL")).thenReturn(List.of(s));
        when(settingRepository.findAllByScopeKey("FEATURES")).thenReturn(List.of());

        Map<String, String> updated = controller.updateGlobal(Map.of("currencyCode", "INR"));
        assertThat(updated).containsEntry("currencyCode", "INR");
        verify(settingRepository).save(any(AppSetting.class));

        assertThat(controller.currency()).containsEntry("currencyCode", "INR");
        assertThat(controller.features()).containsEntry("offlineMode", "true");
    }
}
