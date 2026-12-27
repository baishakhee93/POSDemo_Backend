package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.AppNotification;
import com.pos.entity.NotificationPreference;
import com.pos.entity.UserAccount;
import com.pos.repository.AppNotificationRepository;
import com.pos.repository.DevicePushTokenRepository;
import com.pos.repository.NotificationPreferenceRepository;
import com.pos.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationControllerTest {

    @Mock private AppNotificationRepository notificationRepository;
    @Mock private DevicePushTokenRepository pushTokenRepository;
    @Mock private NotificationPreferenceRepository preferenceRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private NotificationController controller;

    @Test
    void unreadCountMarkReadAndPreferencesWork() {
        UserAccount current = new UserAccount();
        current.setId(17L);
        when(auditLogService.getCurrentUserOrNull()).thenReturn(current);
        when(notificationRepository.countByUserIdAndReadFlagFalse(17L)).thenReturn(3L);
        assertThat(controller.unreadCount()).containsEntry("unreadCount", 3L);

        AppNotification n = new AppNotification();
        when(notificationRepository.findByIdAndUserId(1L, 17L)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any(AppNotification.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThat(controller.markRead(1L).isReadFlag()).isTrue();

        NotificationPreference pref = new NotificationPreference();
        when(preferenceRepository.findFirstByUserId(17L)).thenReturn(Optional.of(pref));
        when(preferenceRepository.save(any(NotificationPreference.class))).thenAnswer(inv -> inv.getArgument(0));

        var updated = controller.updatePreferences(new NotificationController.PreferenceRequest(false, true, true, true));
        assertThat(updated.isLowStockAlerts()).isFalse();
        assertThat(updated.isEmailEnabled()).isTrue();
    }
}
