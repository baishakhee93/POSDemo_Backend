package com.pos.controller;

import com.pos.entity.Permission;
import com.pos.entity.Role;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.PermissionRepository;
import com.pos.repository.RoleRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Roles & Permissions", description = "RBAC roles and permission management")
public class RolePermissionController {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;

    public record RoleRequest(@NotBlank String name, String description, List<Long> permissionIds) {}
    public record AssignPermissionsRequest(@NotNull List<Long> permissionIds) {}

    public RolePermissionController(RoleRepository roleRepository, PermissionRepository permissionRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
    }

    @GetMapping("/roles")
    @Transactional(readOnly = true)
    @Operation(summary = "Get all roles")
    public List<Map<String, Object>> getRoles() {
        return roleRepository.findAll().stream().map(this::toDto).toList();
    }

    @PostMapping("/roles")
    @Transactional
    @Operation(summary = "Create custom role")
    public ResponseEntity<Map<String, Object>> createRole(@Valid @RequestBody RoleRequest req) {
        if (roleRepository.existsByNameIgnoreCase(req.name().trim())) {
            throw new ConflictException("Role already exists: " + req.name());
        }
        Role role = new Role();
        role.setName(req.name().trim().toUpperCase());
        role.setDescription(req.description());
        role.setSystemRole(false);
        if (req.permissionIds() != null) {
            role.setPermissions(new HashSet<>(permissionRepository.findAllById(req.permissionIds())));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(roleRepository.save(role)));
    }

    @GetMapping("/roles/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Role details")
    public Map<String, Object> getRole(@PathVariable Long id) {
        return toDto(findRole(id));
    }

    @PutMapping("/roles/{id}")
    @Transactional
    @Operation(summary = "Update role")
    public Map<String, Object> updateRole(@PathVariable Long id, @Valid @RequestBody RoleRequest req) {
        Role role = findRole(id);
        role.setName(req.name().trim().toUpperCase());
        role.setDescription(req.description());
        if (req.permissionIds() != null) {
            role.setPermissions(new HashSet<>(permissionRepository.findAllById(req.permissionIds())));
        }
        return toDto(roleRepository.save(role));
    }

    @DeleteMapping("/roles/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete custom role")
    public void deleteRole(@PathVariable Long id) {
        Role role = findRole(id);
        if (role.isSystemRole()) {
            throw new ConflictException("Cannot delete system role: " + role.getName());
        }
        roleRepository.delete(role);
    }

    @GetMapping("/permissions")
    @Operation(summary = "Get permissions")
    public List<Permission> getPermissions() {
        return permissionRepository.findAll();
    }

    @GetMapping("/roles/{id}/permissions")
    @Transactional(readOnly = true)
    @Operation(summary = "Get role permissions")
    public Set<Permission> getRolePermissions(@PathVariable Long id) {
        return findRole(id).getPermissions();
    }

    @PutMapping("/roles/{id}/permissions")
    @Transactional
    @Operation(summary = "Assign permissions to role")
    public Map<String, Object> assignPermissions(@PathVariable Long id, @Valid @RequestBody AssignPermissionsRequest req) {
        Role role = findRole(id);
        role.setPermissions(new HashSet<>(permissionRepository.findAllById(req.permissionIds())));
        return toDto(roleRepository.save(role));
    }

    private Role findRole(Long id) {
        return roleRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Role not found: " + id));
    }

    private Map<String, Object> toDto(Role r) {
        return Map.of(
                "id", r.getId(),
                "name", r.getName(),
                "description", r.getDescription() != null ? r.getDescription() : "",
                "systemRole", r.isSystemRole(),
                "permissions", r.getPermissions().stream().map(Permission::getCode).sorted().toList(),
                "createdAt", r.getCreatedAt()
        );
    }
}
