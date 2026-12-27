package com.pos.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.pos.entity.UserAccount;
import com.pos.entity.UserSession;
import com.pos.exception.BadRequestException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.UserAccountRepository;
import com.pos.repository.UserSessionRepository;
import com.pos.security.JwtService;
import com.pos.service.AccountPasswordService;
import com.pos.service.AuditLogService;
import com.pos.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login, JWT tokens, PIN verify, and active sessions")
public class AuthController {

    private final UserAccountRepository userRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditLogService auditLogService;
    private final AccountPasswordService accountPasswordService;
    private final long refreshTokenTtlSeconds;

    // In-memory reset tokens for password reset flow
    private final Map<String, ResetEntry> resetTokens = new ConcurrentHashMap<>();

    private record ResetEntry(String email, Instant expiresAt) {}

    public record LoginRequest(@JsonAlias({"username"}) @NotBlank @Email String email, @NotBlank String password, String deviceInfo) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}
    public record ForgotPasswordRequest(@NotBlank @Email String email) {}
    public record ResetPasswordRequest(@NotBlank String token, @NotBlank String newPassword) {}
    public record ChangePasswordRequest(
            @JsonAlias({"oldPassword", "old_password", "current_password"}) @NotBlank String currentPassword,
            @JsonAlias({"password", "new_password"}) @NotBlank String newPassword
    ) {}
    public record PinVerifyRequest(Long userId, @NotBlank String pin) {}

    public AuthController(
            UserAccountRepository userRepository,
            UserSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuditLogService auditLogService,
            long refreshTokenTtlSeconds
    ) {
        this(userRepository, sessionRepository, passwordEncoder, jwtService, auditLogService, null, refreshTokenTtlSeconds);
    }

    @Autowired
    public AuthController(
            UserAccountRepository userRepository,
            UserSessionRepository sessionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuditLogService auditLogService,
            AccountPasswordService accountPasswordService,
            @Value("${pos.jwt.refresh-token-expiration-seconds:604800}") long refreshTokenTtlSeconds
    ) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.auditLogService = auditLogService;
        this.accountPasswordService = accountPasswordService;
        this.refreshTokenTtlSeconds = refreshTokenTtlSeconds;
    }

    @PostMapping("/login")
    @Operation(summary = "User login")
    public Map<String, Object> login(@Valid @RequestBody LoginRequest request) {
        UserAccount user = userRepository.findByEmailIgnoreCaseAndDeletedFalse(request.email().trim())
                .orElseThrow(() -> new BadRequestException("Invalid email or password"));
        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadRequestException("Invalid email or password");
        }

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = UUID.randomUUID().toString();

        UserSession session = new UserSession();
        session.setUser(user);
        session.setRefreshToken(refreshToken);
        session.setDeviceInfo(request.deviceInfo() != null ? request.deviceInfo() : "POS Client");
        session.setExpiresAt(Instant.now().plusSeconds(refreshTokenTtlSeconds));
        sessionRepository.save(session);

        auditLogService.record("LOGIN", "USER", String.valueOf(user.getId()), null, "User logged in: " + user.getEmail());

        return Map.of(
                "accessToken", accessToken,
                "refreshToken", refreshToken,
                "tokenType", "Bearer",
                "expiresIn", jwtService.getAccessTokenTtlSeconds(),
                "user", toUserSummary(user)
        );
    }

    @PostMapping("/logout")
    @Transactional
    @Operation(summary = "Logout current or specified refresh session")
    public Map<String, Object> logout(@RequestBody(required = false) RefreshRequest request) {
        if (request != null && request.refreshToken() != null) {
            sessionRepository.findByRefreshTokenAndRevokedFalse(request.refreshToken())
                    .ifPresent(s -> {
                        s.setRevoked(true);
                        sessionRepository.save(s);
                    });
        } else {
            UserAccount current = auditLogService.getCurrentUserOrNull();
            if (current != null) {
                sessionRepository.findAllByUserIdAndRevokedFalse(current.getId())
                        .forEach(s -> {
                            s.setRevoked(true);
                            sessionRepository.save(s);
                        });
            }
        }
        return Map.of("message", "Logged out successfully");
    }

    @PostMapping("/refresh")
    @Transactional
    @Operation(summary = "Refresh access token")
    public Map<String, Object> refresh(@Valid @RequestBody RefreshRequest request) {
        UserSession session = sessionRepository.findByRefreshTokenAndRevokedFalse(request.refreshToken())
                .orElseThrow(() -> new BadRequestException("Invalid or revoked refresh token"));
        if (session.getExpiresAt().isBefore(Instant.now())) {
            session.setRevoked(true);
            sessionRepository.save(session);
            throw new BadRequestException("Refresh token expired");
        }
        UserAccount user = session.getUser();
        String newAccessToken = jwtService.generateAccessToken(user);
        return Map.of(
                "accessToken", newAccessToken,
                "refreshToken", session.getRefreshToken(),
                "tokenType", "Bearer",
                "expiresIn", jwtService.getAccessTokenTtlSeconds()
        );
    }

    @PostMapping({"/forgot-password", "/password/forgot"})
    @Operation(summary = "Request password reset")
    public Map<String, Object> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String token = UUID.randomUUID().toString();
        userRepository.findByEmailIgnoreCaseAndDeletedFalse(request.email().trim())
                .ifPresent(u -> resetTokens.put(token, new ResetEntry(u.getEmail(), Instant.now().plusSeconds(900))));
        return Map.of("message", "If the account exists, a password reset token has been generated", "resetToken", token);
    }

    @PostMapping({"/reset-password", "/password/reset"})
    @Operation(summary = "Reset password")
    public Map<String, Object> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        ResetEntry entry = resetTokens.remove(request.token());
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Invalid or expired reset token");
        }
        UserAccount user = userRepository.findByEmailIgnoreCaseAndDeletedFalse(entry.email())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        if (accountPasswordService != null) {
            accountPasswordService.applyPassword(user, request.newPassword(), passwordEncoder);
        } else {
            user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        }
        userRepository.save(user);
        return Map.of("message", "Password reset successfully");
    }

    @RequestMapping(value = {"/change-password", "/password"}, method = {RequestMethod.POST, RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Change password")
    public Map<String, Object> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        UserAccount user = requireCurrentUser();
        if (accountPasswordService != null) {
            accountPasswordService.changeOwnPassword(user, request.currentPassword(), request.newPassword(), passwordEncoder);
        } else {
            if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
                throw new BadRequestException("Current password is incorrect");
            }
            user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        }
        userRepository.save(user);
        return Map.of("message", "Password changed successfully");
    }

    @PostMapping("/pin/verify")
    @Transactional(readOnly = true)
    @Operation(summary = "Verify cashier PIN")
    public Map<String, Object> verifyPin(@Valid @RequestBody PinVerifyRequest request) {
        UserAccount user = request.userId() != null
                ? userRepository.findById(request.userId()).orElseThrow(() -> new ResourceNotFoundException("User not found"))
                : requireCurrentUser();
        boolean valid = user.getPinHash() != null && passwordEncoder.matches(request.pin(), user.getPinHash());
        if (!valid) {
            throw new BadRequestException("Invalid cashier PIN");
        }
        return Map.of("verified", true, "userId", user.getId(), "fullName", user.getFullName());
    }

    @GetMapping("/me")
    @Transactional(readOnly = true)
    @Operation(summary = "Current user profile")
    public Map<String, Object> me() {
        return toUserSummary(requireCurrentUser());
    }

    @GetMapping("/sessions")
    @Transactional(readOnly = true)
    @Operation(summary = "Active sessions")
    public List<Map<String, Object>> sessions() {
        UserAccount user = requireCurrentUser();
        return sessionRepository.findAllByUserIdAndRevokedFalse(user.getId()).stream()
                .map(s -> Map.<String, Object>of(
                        "id", s.getId(),
                        "deviceInfo", s.getDeviceInfo() != null ? s.getDeviceInfo() : "",
                        "expiresAt", s.getExpiresAt(),
                        "createdAt", s.getCreatedAt()
                ))
                .toList();
    }

    @DeleteMapping("/sessions/{id}")
    @Transactional
    @Operation(summary = "Revoke session")
    public ResponseEntity<Void> revokeSession(@PathVariable Long id) {
        UserSession session = sessionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + id));
        session.setRevoked(true);
        sessionRepository.save(session);
        return ResponseEntity.noContent().build();
    }

    private UserAccount requireCurrentUser() {
        UserAccount user = auditLogService.getCurrentUserOrNull();
        if (user == null) {
            throw new BadRequestException("No authenticated user found");
        }
        return user;
    }

    private Map<String, Object> toUserSummary(UserAccount user) {
        List<String> roles = user.getRoles().stream().map(r -> r.getName()).toList();
        String primaryRole = roles.isEmpty() ? "" : roles.get(0);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", user.getId());
        summary.put("fullName", user.getFullName());
        summary.put("email", user.getEmail());
        summary.put("phone", user.getPhone() != null ? user.getPhone() : "");
        String img = FileStorageService.toAbsoluteUrl(user.getImageUrl());
        summary.put("imageUrl", img != null ? img : "");
        summary.put("active", user.isActive());
        summary.put("approvalStatus", user.getAccountStatus());
        summary.put("approvalReason", user.getApprovalReason() != null ? user.getApprovalReason() : "");
        summary.put("role", primaryRole);
        summary.put("roles", roles);
        summary.put("storeIds", user.getStores().stream().map(s -> s.getId()).toList());
        return summary;
    }
}
