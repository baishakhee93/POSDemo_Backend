package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.PosDevice;
import com.pos.entity.PosTerminal;
import com.pos.repository.PosDeviceRepository;
import com.pos.repository.PosTerminalRepository;
import com.pos.repository.StoreRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceTerminalControllerTest {

    @Mock private PosDeviceRepository deviceRepository;
    @Mock private PosTerminalRepository terminalRepository;
    @Mock private StoreRepository storeRepository;

    @InjectMocks
    private DeviceTerminalController controller;

    @Test
    void registerDeviceHeartbeatAndCreateTerminal() {
        when(deviceRepository.findByDeviceUuid("uuid-1")).thenReturn(Optional.empty());
        when(deviceRepository.save(any(PosDevice.class))).thenAnswer(inv -> {
            PosDevice d = inv.getArgument(0);
            d.setId(1L);
            return d;
        });

        var reg = controller.registerDevice(new DeviceTerminalController.DeviceRegisterRequest("uuid-1", "Tab 1", "android", "1.0.0", null));
        assertThat(reg.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(reg.getBody()).containsEntry("platform", "ANDROID");

        when(terminalRepository.existsByTerminalCodeIgnoreCase("t-1")).thenReturn(false);
        when(terminalRepository.save(any(PosTerminal.class))).thenAnswer(inv -> {
            PosTerminal t = inv.getArgument(0);
            t.setId(1L);
            ReflectionTestUtils.setField(t, "createdAt", Instant.now());
            return t;
        });

        var term = controller.createTerminal(new DeviceTerminalController.TerminalRequest("t-1", "Counter 1", null, null, true));
        assertThat(term.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(term.getBody()).containsEntry("terminalCode", "T-1");
    }
}
