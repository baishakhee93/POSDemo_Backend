package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.pos.entity.UserAccount;
import com.pos.repository.UserAccountRepository;
import com.pos.service.AccountDeletionService;
import com.pos.service.AccountPasswordService;
import com.pos.service.AuditLogService;
import com.pos.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@Tag(name = "Account Profile", description = "View/update current account profile and request account deletion")
public class ProfileController {

    public record ProfileUpdateRequest(
            String fullName,
            String phone,
            @JsonAlias({"image", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "photoUrl"}) String imageUrl
    ) {
        public ProfileUpdateRequest(String fullName, String phone) {
            this(fullName, phone, null);
        }
    }
    public record ImageUrlRequest(
            @JsonAlias({"image", "avatar", "avatarUrl", "profileImage", "profileImageUrl", "photoUrl"}) String imageUrl
    ) {}
    public record ChangePasswordBody(
            @JsonAlias({"oldPassword", "old_password", "current_password"}) @NotBlank String currentPassword,
            @JsonAlias({"password", "new_password"}) @NotBlank String newPassword
    ) {}
    public record DeleteAccountRequestBody(String reason) {}

    private final AuditLogService auditLogService;
    private final UserAccountRepository userAccountRepository;
    private final AccountDeletionService accountDeletionService;

    @Autowired(required = false)
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private AccountPasswordService accountPasswordService;

    @Autowired(required = false)
    private FileStorageService fileStorageService;

    public ProfileController(
            AuditLogService auditLogService,
            UserAccountRepository userAccountRepository,
            AccountDeletionService accountDeletionService
    ) {
        this.auditLogService = auditLogService;
        this.userAccountRepository = userAccountRepository;
        this.accountDeletionService = accountDeletionService;
    }

    @GetMapping("/api/v1/me")
    @Transactional(readOnly = true)
    @Operation(summary = "Current account role, store access, approval and deletion request status")
    public Map<String, Object> me() {
        UserAccount user = requireCurrentUser();
        return profileDto(user);
    }

    @RequestMapping(value = "/api/v1/me", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Update current authenticated account profile (fullName and phone)")
    public Map<String, Object> updateMe(@RequestBody ProfileUpdateRequest request) {
        UserAccount user = requireCurrentUser();
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone().trim());
        }
        if (request.imageUrl() != null) {
            user.setImageUrl(normalizeImageUrl(request.imageUrl()));
        }
        UserAccount saved = userAccountRepository.save(user);
        return profileDto(saved);
    }

    @PostMapping(value = {"/api/v1/me/image", "/api/v1/me/avatar"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Upload current user or vendor profile image")
    public Map<String, Object> uploadMyImage(
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "image", required = false) MultipartFile image
    ) throws IOException {
        if (fileStorageService == null) {
            throw new IllegalStateException("File storage service is not configured");
        }
        UserAccount user = requireCurrentUser();
        user.setImageUrl(fileStorageService.storeImage(file, image, user));
        return profileDto(userAccountRepository.save(user));
    }

    @RequestMapping(value = {"/api/v1/me/image", "/api/v1/me/avatar"}, method = {RequestMethod.PUT, RequestMethod.PATCH}, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Update current user or vendor profile image URL")
    public Map<String, Object> updateMyImageUrl(@RequestBody ImageUrlRequest request) {
        UserAccount user = requireCurrentUser();
        user.setImageUrl(normalizeImageUrl(request.imageUrl()));
        return profileDto(userAccountRepository.save(user));
    }

    @RequestMapping(value = {"/api/v1/me/password", "/api/v1/me/change-password"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Change current user or vendor password")
    public Map<String, Object> changeMyPassword(@Valid @RequestBody ChangePasswordBody request) {
        if (passwordEncoder == null || accountPasswordService == null) {
            throw new IllegalStateException("Password service is not configured");
        }
        UserAccount user = requireCurrentUser();
        accountPasswordService.changeOwnPassword(user, request.currentPassword(), request.newPassword(), passwordEncoder);
        userAccountRepository.save(user);
        return Map.of("message", "Password changed successfully");
    }

    @PostMapping("/api/v1/me/delete-request")
    @Operation(summary = "Submit an account deletion request to Super Admin (works for both users and vendors)")
    public ResponseEntity<Map<String, Object>> requestAccountDeletion(
            @RequestBody(required = false) DeleteAccountRequestBody body
    ) {
        UserAccount user = requireCurrentUser();
        String reason = body != null ? body.reason() : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(accountDeletionService.submitRequest(user, reason));
    }

    @GetMapping("/api/v1/me/delete-request")
    @Operation(summary = "Check current user's account deletion request status")
    public Map<String, Object> getDeletionRequestStatus() {
        return accountDeletionService.currentStatus(requireCurrentUser());
    }

    @DeleteMapping("/api/v1/me/delete-request")
    @Operation(summary = "Cancel pending account deletion request")
    public Map<String, Object> cancelDeletionRequest() {
        return accountDeletionService.cancelPending(requireCurrentUser());
    }

    private UserAccount requireCurrentUser() {
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) throw new com.pos.exception.BadRequestException("Authentication is required");
        return user;
    }

    private String normalizeImageUrl(String raw) {
        return fileStorageService != null
                ? fileStorageService.normalizeImageUrl(raw)
                : ((raw == null || raw.isBlank()) ? null : raw.trim());
    }

    private Map<String, Object> profileDto(UserAccount user) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", user.getId());
        dto.put("fullName", user.getFullName());
        dto.put("email", user.getEmail());
        dto.put("phone", user.getPhone() == null ? "" : user.getPhone());
        String img = FileStorageService.toAbsoluteUrl(user.getImageUrl());
        dto.put("imageUrl", img == null ? "" : img);
        dto.put("roles", user.getRoles().stream().map(role -> role.getName()).toList());
        dto.put("storeIds", user.getStores().stream().map(store -> store.getId()).toList());
        dto.put("approvalStatus", user.getAccountStatus());
        dto.put("approvalReason", user.getApprovalReason() == null ? "" : user.getApprovalReason());
        dto.put("deletionRequestStatus", accountDeletionService.latestStatusLabel(user.getId()));
        return dto;
    }
}
