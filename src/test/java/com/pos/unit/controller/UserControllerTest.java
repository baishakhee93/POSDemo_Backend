package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Permission;
import com.pos.entity.Role;
import com.pos.entity.UserAccount;
import com.pos.repository.OrganizationRepository;
import com.pos.repository.RoleRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import com.pos.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock private UserAccountRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private UserController controller;

    @Test
    void createSoftDeleteAndMyPermissionsWork() {
        when(userRepository.existsByEmailIgnoreCaseAndDeletedFalse("cashier@pos.local")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("encoded");
        when(userRepository.save(any(UserAccount.class))).thenAnswer(inv -> {
            UserAccount u = inv.getArgument(0);
            u.setId(10L);
            ReflectionTestUtils.setField(u, "createdAt", Instant.now());
            return u;
        });

        var created = controller.create(new UserController.CreateUserRequest(
                "Cashier", "cashier@pos.local", "123", "Pass@123", "1234", null, null, null
        ));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).containsEntry("email", "cashier@pos.local");

        Permission p = new Permission();
        p.setCode("POS_SELL");
        Role r = new Role();
        r.setPermissions(Set.of(p));
        UserAccount current = new UserAccount();
        current.setRoles(Set.of(r));
        when(auditLogService.getCurrentUserOrNull()).thenReturn(current);
        assertThat(controller.myPermissions()).containsExactly("POS_SELL");

        UserAccount u = new UserAccount();
        u.setId(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(u));
        controller.softDelete(10L);
        assertThat(u.isDeleted()).isTrue();
        assertThat(u.isActive()).isFalse();
    }
}
