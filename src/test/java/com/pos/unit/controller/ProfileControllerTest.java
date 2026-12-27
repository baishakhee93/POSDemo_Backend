package com.pos.unit.controller;

import com.pos.controller.ProfileController;
import com.pos.entity.Role;
import com.pos.entity.UserAccount;
import com.pos.repository.UserAccountRepository;
import com.pos.service.AccountDeletionService;
import com.pos.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileControllerTest {

    @Mock private AuditLogService auditLogService;
    @Mock private UserAccountRepository userAccountRepository;
    @Mock private AccountDeletionService accountDeletionService;

    @InjectMocks
    private ProfileController controller;

    @Test
    void returnsUpdatesProfileAndHandlesDeletionRequests() {
        Role role = new Role();
        role.setName("CUSTOMER");
        UserAccount user = new UserAccount();
        user.setId(7L);
        user.setFullName("Before Name");
        user.setEmail("buyer@pos.local");
        user.setPhone("9999999999");
        user.setAccountStatus("APPROVED");
        user.setRoles(Set.of(role));
        user.setStores(Set.of());

        when(auditLogService.getCurrentUserOrNull()).thenReturn(user);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(accountDeletionService.latestStatusLabel(7L)).thenReturn("NONE");
        when(accountDeletionService.submitRequest(eq(user), eq("Closing account")))
                .thenReturn(Map.of("id", 1L, "status", "PENDING"));
        when(accountDeletionService.currentStatus(user))
                .thenReturn(Map.of("id", 1L, "status", "PENDING"));
        when(accountDeletionService.cancelPending(user))
                .thenReturn(Map.of("id", 1L, "status", "CANCELLED"));

        Map<String, Object> me = controller.me();
        assertThat(me).containsEntry("fullName", "Before Name")
                .containsEntry("deletionRequestStatus", "NONE");

        Map<String, Object> updated = controller.updateMe(new ProfileController.ProfileUpdateRequest("After Name", "9111111111"));
        assertThat(updated)
                .containsEntry("fullName", "After Name")
                .containsEntry("phone", "9111111111");

        var deleteReq = controller.requestAccountDeletion(new ProfileController.DeleteAccountRequestBody("Closing account"));
        assertThat(deleteReq.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(deleteReq.getBody()).containsEntry("status", "PENDING");
        assertThat(controller.getDeletionRequestStatus()).containsEntry("status", "PENDING");
        assertThat(controller.cancelDeletionRequest()).containsEntry("status", "CANCELLED");
    }
}
