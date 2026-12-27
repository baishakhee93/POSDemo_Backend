package com.pos.controller;

import com.pos.entity.PosDevice;
import com.pos.entity.PosTerminal;
import com.pos.entity.Store;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.PosDeviceRepository;
import com.pos.repository.PosTerminalRepository;
import com.pos.repository.StoreRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Devices & Terminals", description = "POS device registration, heartbeat, and terminal management")
public class DeviceTerminalController {

    private final PosDeviceRepository deviceRepository;
    private final PosTerminalRepository terminalRepository;
    private final StoreRepository storeRepository;

    public record DeviceRegisterRequest(
            @NotBlank String deviceUuid,
            @NotBlank String deviceName,
            @NotBlank String platform,
            String appVersion,
            Long storeId
    ) {}

    public record DeviceStatusRequest(@NotNull Boolean active) {}

    public record TerminalRequest(
            @NotBlank String terminalCode,
            @NotBlank String name,
            Long storeId,
            Long deviceId,
            Boolean active
    ) {}

    public DeviceTerminalController(
            PosDeviceRepository deviceRepository,
            PosTerminalRepository terminalRepository,
            StoreRepository storeRepository
    ) {
        this.deviceRepository = deviceRepository;
        this.terminalRepository = terminalRepository;
        this.storeRepository = storeRepository;
    }

    @PostMapping("/devices/register")
    @Operation(summary = "Register POS device")
    public ResponseEntity<Map<String, Object>> registerDevice(@Valid @RequestBody DeviceRegisterRequest req) {
        PosDevice device = deviceRepository.findByDeviceUuid(req.deviceUuid().trim()).orElseGet(PosDevice::new);
        device.setDeviceUuid(req.deviceUuid().trim());
        device.setDeviceName(req.deviceName().trim());
        device.setPlatform(req.platform().trim().toUpperCase());
        device.setAppVersion(req.appVersion());
        if (req.storeId() != null) {
            Store store = storeRepository.findById(req.storeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Store not found: " + req.storeId()));
            device.setStore(store);
        }
        device.setLastHeartbeatAt(Instant.now());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDeviceDto(deviceRepository.save(device)));
    }

    @GetMapping("/devices")
    @Transactional(readOnly = true)
    @Operation(summary = "List devices")
    public List<Map<String, Object>> listDevices() {
        return deviceRepository.findAll().stream().map(this::toDeviceDto).toList();
    }

    @GetMapping("/devices/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Device details")
    public Map<String, Object> getDevice(@PathVariable Long id) {
        return toDeviceDto(findDevice(id));
    }

    @PostMapping("/devices/{id}/heartbeat")
    @Operation(summary = "Update device availability heartbeat")
    public Map<String, Object> heartbeat(@PathVariable Long id) {
        PosDevice device = findDevice(id);
        device.setLastHeartbeatAt(Instant.now());
        return toDeviceDto(deviceRepository.save(device));
    }

    @PatchMapping("/devices/{id}/status")
    @Operation(summary = "Enable/disable device")
    public Map<String, Object> updateDeviceStatus(@PathVariable Long id, @Valid @RequestBody DeviceStatusRequest req) {
        PosDevice device = findDevice(id);
        device.setActive(req.active());
        return toDeviceDto(deviceRepository.save(device));
    }

    @DeleteMapping("/devices/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Unregister device")
    public void deleteDevice(@PathVariable Long id) {
        PosDevice device = findDevice(id);
        terminalRepository.findAllByDeviceId(id).forEach(t -> t.setDevice(null));
        deviceRepository.delete(device);
    }

    @GetMapping("/terminals")
    @Transactional(readOnly = true)
    @Operation(summary = "Get POS terminals")
    public List<Map<String, Object>> listTerminals() {
        return terminalRepository.findAll().stream().map(this::toTerminalDto).toList();
    }

    @PostMapping("/terminals")
    @Operation(summary = "Create terminal")
    public ResponseEntity<Map<String, Object>> createTerminal(@Valid @RequestBody TerminalRequest req) {
        if (terminalRepository.existsByTerminalCodeIgnoreCase(req.terminalCode().trim())) {
            throw new ConflictException("Terminal code already exists: " + req.terminalCode());
        }
        PosTerminal terminal = new PosTerminal();
        applyTerminal(terminal, req);
        return ResponseEntity.status(HttpStatus.CREATED).body(toTerminalDto(terminalRepository.save(terminal)));
    }

    @PutMapping("/terminals/{id}")
    @Operation(summary = "Update terminal")
    public Map<String, Object> updateTerminal(@PathVariable Long id, @Valid @RequestBody TerminalRequest req) {
        PosTerminal terminal = terminalRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Terminal not found: " + id));
        applyTerminal(terminal, req);
        return toTerminalDto(terminalRepository.save(terminal));
    }

    private PosDevice findDevice(Long id) {
        return deviceRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Device not found: " + id));
    }

    private void applyTerminal(PosTerminal terminal, TerminalRequest req) {
        terminal.setTerminalCode(req.terminalCode().trim().toUpperCase());
        terminal.setName(req.name().trim());
        if (req.storeId() != null) {
            terminal.setStore(storeRepository.findById(req.storeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Store not found")));
        }
        if (req.deviceId() != null) {
            terminal.setDevice(findDevice(req.deviceId()));
        }
        if (req.active() != null) {
            terminal.setActive(req.active());
        }
    }

    private Map<String, Object> toDeviceDto(PosDevice d) {
        return Map.of(
                "id", d.getId(),
                "deviceUuid", d.getDeviceUuid(),
                "deviceName", d.getDeviceName(),
                "platform", d.getPlatform(),
                "appVersion", d.getAppVersion() != null ? d.getAppVersion() : "",
                "storeId", d.getStore() != null ? d.getStore().getId() : 0L,
                "active", d.isActive(),
                "lastHeartbeatAt", d.getLastHeartbeatAt()
        );
    }

    private Map<String, Object> toTerminalDto(PosTerminal t) {
        return Map.of(
                "id", t.getId(),
                "terminalCode", t.getTerminalCode(),
                "name", t.getName(),
                "storeId", t.getStore() != null ? t.getStore().getId() : 0L,
                "deviceId", t.getDevice() != null ? t.getDevice().getId() : 0L,
                "active", t.isActive(),
                "createdAt", t.getCreatedAt()
        );
    }
}
