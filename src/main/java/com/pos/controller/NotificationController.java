package com.pos.controller;

import com.pos.entity.AppNotification;
import com.pos.entity.DevicePushToken;
import com.pos.entity.NotificationPreference;
import com.pos.entity.UserAccount;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.AppNotificationRepository;
import com.pos.repository.DevicePushTokenRepository;
import com.pos.repository.NotificationPreferenceRepository;
import com.pos.service.AuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "In-app notifications, push tokens, and preferences")
public class NotificationController {

    private final AppNotificationRepository notificationRepository;
    private final DevicePushTokenRepository pushTokenRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final AuditLogService auditLogService;

    public record PushTokenRequest(@NotBlank String platform, @NotBlank String token) {}
    public record PreferenceRequest(boolean lowStockAlerts, boolean dailySalesSummary, boolean pushEnabled, boolean emailEnabled) {}

    public NotificationController(
            AppNotificationRepository notificationRepository,
            DevicePushTokenRepository pushTokenRepository,
            NotificationPreferenceRepository preferenceRepository,
            AuditLogService auditLogService
    ) {
        this.notificationRepository = notificationRepository;
        this.pushTokenRepository = pushTokenRepository;
        this.preferenceRepository = preferenceRepository;
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @Operation(summary = "List notifications")
    public List<AppNotification> list() {
        return notificationRepository.findAllByUserIdOrderByCreatedAtDesc(requireCurrentUserId());
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Unread notification count")
    public Map<String, Long> unreadCount() {
        return Map.of("unreadCount", notificationRepository.countByUserIdAndReadFlagFalse(requireCurrentUserId()));
    }

    @PatchMapping({"/{id}/read", "/{id}"})
    @Operation(summary = "Mark notification as read")
    public AppNotification markRead(@PathVariable Long id) {
        AppNotification n = notificationRepository.findByIdAndUserId(id, requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + id));
        n.setReadFlag(true);
        return notificationRepository.save(n);
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark all notifications as read")
    public Map<String, Object> markAllRead() {
        List<AppNotification> all = notificationRepository.findAllByUserIdOrderByCreatedAtDesc(requireCurrentUserId());
        all.forEach(n -> n.setReadFlag(true));
        notificationRepository.saveAll(all);
        return Map.of("markedRead", all.size());
    }

    @PostMapping("/device-token")
    @Operation(summary = "Register push notification token")
    public ResponseEntity<DevicePushToken> registerToken(@Valid @RequestBody PushTokenRequest req) {
        DevicePushToken t = pushTokenRepository.findByToken(req.token()).orElseGet(DevicePushToken::new);
        UserAccount current = auditLogService.getCurrentUserOrNull();
        t.setUserId(current != null ? current.getId() : null);
        t.setPlatform(req.platform().trim().toUpperCase());
        t.setToken(req.token().trim());
        return ResponseEntity.status(HttpStatus.CREATED).body(pushTokenRepository.save(t));
    }

    @GetMapping("/preferences")
    @Operation(summary = "Notification settings")
    public NotificationPreference preferences() {
        UserAccount current = auditLogService.getCurrentUserOrNull();
        Long uid = current != null ? current.getId() : 0L;
        return preferenceRepository.findFirstByUserId(uid).orElseGet(() -> {
            NotificationPreference p = new NotificationPreference();
            p.setUserId(uid);
            return preferenceRepository.save(p);
        });
    }

    @PutMapping("/preferences")
    @Operation(summary = "Update notification preferences")
    public NotificationPreference updatePreferences(@RequestBody PreferenceRequest req) {
        NotificationPreference p = preferences();
        p.setLowStockAlerts(req.lowStockAlerts());
        p.setDailySalesSummary(req.dailySalesSummary());
        p.setPushEnabled(req.pushEnabled());
        p.setEmailEnabled(req.emailEnabled());
        return preferenceRepository.save(p);
    }

    private Long requireCurrentUserId() {
        UserAccount current = auditLogService.getCurrentUserOrNull();
        if (current == null) {
            throw new com.pos.exception.BadRequestException("Authentication is required");
        }
        return current.getId();
    }
}
