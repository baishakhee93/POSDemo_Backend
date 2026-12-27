package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.pos.entity.Role;
import com.pos.entity.Store;
import com.pos.entity.UserAccount;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.OrganizationRepository;
import com.pos.repository.RoleRepository;
import com.pos.repository.StoreRepository;
import com.pos.repository.UserAccountRepository;
import com.pos.service.AccountPasswordService;
import com.pos.service.AuditLogService;
import com.pos.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "User management, roles, store assignments, and cashier PINs")
public class UserController {

    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final StoreRepository storeRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private AccountPasswordService accountPasswordService;

    @Autowired(required = false)
    private FileStorageService fileStorageService;

    public record CreateUserRequest(
            @NotBlank String fullName,
            @NotBlank @Email String email,
            String phone,
            @NotBlank String password,
            String pin,
            Long organizationId,
            List<Long> roleIds,
            List<Long> storeIds,
            @JsonAlias({"image", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "photoUrl"}) String imageUrl
    ) {
        public CreateUserRequest(
                String fullName,
                String email,
                String phone,
                String password,
                String pin,
                Long organizationId,
                List<Long> roleIds,
                List<Long> storeIds
        ) {
            this(fullName, email, phone, password, pin, organizationId, roleIds, storeIds, null);
        }
    }

    public record UpdateUserRequest(
            @NotBlank String fullName,
            String phone,
            Boolean active,
            @JsonAlias({"image", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "photoUrl"}) String imageUrl
    ) {
        public UpdateUserRequest(String fullName, String phone, Boolean active) {
            this(fullName, phone, active, null);
        }
    }
    public record UserPasswordRequest(@JsonAlias({"password", "new_password"}) @NotBlank String newPassword) {}
    public record UserImageRequest(@JsonAlias({"image", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "photoUrl"}) String imageUrl) {}
    public record StatusRequest(@NotNull Boolean active) {}
    public record IdListRequest(@NotNull List<Long> ids) {}
    public record ResetPinRequest(@NotBlank String newPin) {}

    public UserController(
            UserAccountRepository userRepository,
            RoleRepository roleRepository,
            StoreRepository storeRepository,
            OrganizationRepository organizationRepository,
            PasswordEncoder passwordEncoder,
            AuditLogService auditLogService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.storeRepository = storeRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    @Operation(summary = "Get all permitted users")
    public List<Map<String, Object>> list() {
        return userRepository.findAllByDeletedFalse().stream().map(this::toDto).toList();
    }

    @PostMapping
    @Transactional
    @Operation(summary = "Create user")
    public ResponseEntity<Map<String, Object>> create(@Valid @RequestBody CreateUserRequest req) {
        if (userRepository.existsByEmailIgnoreCaseAndDeletedFalse(req.email().trim())) {
            throw new ConflictException("User email already exists: " + req.email());
        }
        UserAccount user = new UserAccount();
        user.setFullName(req.fullName().trim());
        user.setEmail(req.email().trim().toLowerCase());
        user.setPhone(req.phone());
        user.setImageUrl(normalizeImageUrl(req.imageUrl()));
        if (accountPasswordService != null) {
            accountPasswordService.applyPassword(user, req.password(), passwordEncoder);
        } else {
            user.setPasswordHash(passwordEncoder.encode(req.password()));
        }
        if (req.pin() != null && !req.pin().isBlank()) {
            user.setPinHash(passwordEncoder.encode(req.pin()));
        }
        if (req.organizationId() != null) {
            user.setOrganization(organizationRepository.findById(req.organizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organization not found")));
        }
        if (req.roleIds() != null && !req.roleIds().isEmpty()) {
            user.setRoles(new HashSet<>(roleRepository.findAllById(req.roleIds())));
        }
        if (req.storeIds() != null && !req.storeIds().isEmpty()) {
            user.setStores(new HashSet<>(storeRepository.findAllById(req.storeIds())));
        }
        UserAccount saved = userRepository.save(user);
        auditLogService.record("CREATE", "USER", String.valueOf(saved.getId()), null, "Created user " + saved.getEmail());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(saved));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    @Operation(summary = "Get user details")
    public Map<String, Object> getById(@PathVariable Long id) {
        return toDto(findActiveUser(id));
    }

    @PutMapping("/{id}")
    @Transactional
    @Operation(summary = "Update user")
    public Map<String, Object> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest req) {
        UserAccount user = findActiveUser(id);
        user.setFullName(req.fullName().trim());
        user.setPhone(req.phone());
        if (req.active() != null) {
            user.setActive(req.active());
        }
        if (req.imageUrl() != null) {
            user.setImageUrl(normalizeImageUrl(req.imageUrl()));
        }
        return toDto(userRepository.save(user));
    }

    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @RequestMapping(value = {"/{id}/password", "/{id}/change-password", "/{id}/reset-password"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Super Admin changes user password")
    public Map<String, Object> changeUserPassword(@PathVariable Long id, @Valid @RequestBody UserPasswordRequest req) {
        UserAccount user = findActiveUser(id);
        if (accountPasswordService != null) {
            accountPasswordService.applyPassword(user, req.newPassword(), passwordEncoder);
        } else {
            user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        }
        userRepository.save(user);
        auditLogService.record("ADMIN_USER_PASSWORD_CHANGED", "USER", String.valueOf(id), null, user.getEmail());
        return Map.of("message", "Password updated successfully", "userId", id);
    }

    @PostMapping(value = "/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Upload user profile image")
    public Map<String, Object> uploadUserImage(
            @PathVariable Long id,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        if (fileStorageService == null) {
            throw new IllegalStateException("File storage service is not configured");
        }
        UserAccount user = findActiveUser(id);
        user.setImageUrl(fileStorageService.storeImage(file, image, user));
        return toDto(userRepository.save(user));
    }

    @RequestMapping(value = "/{id}/image", method = {RequestMethod.PUT, RequestMethod.PATCH}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Update user profile image URL")
    public Map<String, Object> updateUserImageUrl(@PathVariable Long id, @RequestBody UserImageRequest req) {
        UserAccount user = findActiveUser(id);
        user.setImageUrl(normalizeImageUrl(req.imageUrl()));
        return toDto(userRepository.save(user));
    }

    @DeleteMapping("/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Soft delete user")
    public void softDelete(@PathVariable Long id) {
        UserAccount user = findActiveUser(id);
        user.setDeleted(true);
        user.setActive(false);
        userRepository.save(user);
    }

    @PatchMapping("/{id}/status")
    @Transactional
    @Operation(summary = "Activate/deactivate user")
    public Map<String, Object> changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) {
        UserAccount user = findActiveUser(id);
        user.setActive(req.active());
        return toDto(userRepository.save(user));
    }

    @PutMapping("/{id}/roles")
    @Transactional
    @Operation(summary = "Assign roles to user")
    public Map<String, Object> assignRoles(@PathVariable Long id, @Valid @RequestBody IdListRequest req) {
        UserAccount user = findActiveUser(id);
        Set<Role> roles = new HashSet<>(roleRepository.findAllById(req.ids()));
        user.setRoles(roles);
        return toDto(userRepository.save(user));
    }

    @PutMapping("/{id}/stores")
    @Transactional
    @Operation(summary = "Assign stores to user")
    public Map<String, Object> assignStores(@PathVariable Long id, @Valid @RequestBody IdListRequest req) {
        UserAccount user = findActiveUser(id);
        Set<Store> stores = new HashSet<>(storeRepository.findAllById(req.ids()));
        user.setStores(stores);
        return toDto(userRepository.save(user));
    }

    @PostMapping("/{id}/reset-pin")
    @Transactional
    @Operation(summary = "Reset cashier PIN")
    public Map<String, Object> resetPin(@PathVariable Long id, @Valid @RequestBody ResetPinRequest req) {
        UserAccount user = findActiveUser(id);
        user.setPinHash(passwordEncoder.encode(req.newPin()));
        userRepository.save(user);
        return Map.of("message", "PIN reset successfully", "userId", id);
    }

    @GetMapping("/me/permissions")
    @Transactional(readOnly = true)
    @Operation(summary = "Current user permissions")
    public List<String> myPermissions() {
        UserAccount current = auditLogService.getCurrentUserOrNull();
        if (current == null) {
            return List.of();
        }
        return current.getRoles().stream()
                .flatMap(r -> r.getPermissions().stream())
                .map(p -> p.getCode())
                .distinct()
                .sorted()
                .toList();
    }

    private UserAccount findActiveUser(Long id) {
        return userRepository.findById(id)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    private String normalizeImageUrl(String raw) {
        return fileStorageService != null
                ? fileStorageService.normalizeImageUrl(raw)
                : ((raw == null || raw.isBlank()) ? null : raw.trim());
    }

    private Map<String, Object> toDto(UserAccount u) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", u.getId());
        map.put("fullName", u.getFullName());
        map.put("email", u.getEmail());
        map.put("phone", u.getPhone());
        String img = FileStorageService.toAbsoluteUrl(u.getImageUrl());
        map.put("imageUrl", img == null ? "" : img);
        map.put("active", u.isActive());
        map.put("approvalStatus", u.getAccountStatus());
        map.put("approvalReason", u.getApprovalReason());
        map.put("roles", u.getRoles().stream().map(Role::getName).toList());
        map.put("storeIds", u.getStores().stream().map(Store::getId).toList());
        map.put("createdAt", u.getCreatedAt());
        return map;
    }
}
