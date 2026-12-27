package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Permission;
import com.pos.entity.Role;
import com.pos.exception.ConflictException;
import com.pos.repository.PermissionRepository;
import com.pos.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RolePermissionControllerTest {

    @Mock private RoleRepository roleRepository;
    @Mock private PermissionRepository permissionRepository;

    @InjectMocks
    private RolePermissionController controller;

    @Test
    void createCustomRoleAndRejectDeletingSystemRole() {
        Permission p = new Permission();
        p.setId(1L);
        p.setCode("POS_SELL");

        when(roleRepository.existsByNameIgnoreCase("Supervisor")).thenReturn(false);
        when(permissionRepository.findAllById(List.of(1L))).thenReturn(List.of(p));
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role r = inv.getArgument(0);
            r.setId(5L);
            ReflectionTestUtils.setField(r, "createdAt", Instant.now());
            return r;
        });

        var created = controller.createRole(new RolePermissionController.RoleRequest("Supervisor", "Desc", List.of(1L)));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody()).containsEntry("name", "SUPERVISOR");

        Role systemRole = new Role();
        systemRole.setId(1L);
        systemRole.setName("SUPER_ADMIN");
        systemRole.setSystemRole(true);
        when(roleRepository.findById(1L)).thenReturn(Optional.of(systemRole));

        assertThatThrownBy(() -> controller.deleteRole(1L)).isInstanceOf(ConflictException.class);
    }
}
