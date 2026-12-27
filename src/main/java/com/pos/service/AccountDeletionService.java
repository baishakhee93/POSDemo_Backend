package com.pos.service;

import com.pos.entity.*;
import com.pos.exception.BadRequestException;
import com.pos.exception.ConflictException;
import com.pos.exception.ResourceNotFoundException;
import com.pos.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class AccountDeletionService {

    private final AccountDeletionRequestRepository deletionRepository;
    private final UserAccountRepository userRepository;
    private final UserSessionRepository sessionRepository;
    private final StoreRepository storeRepository;
    private final ProductRepository productRepository;
    private final AppNotificationRepository notificationRepository;
    private final AuditLogService auditLogService;

    public AccountDeletionService(
            AccountDeletionRequestRepository deletionRepository,
            UserAccountRepository userRepository,
            UserSessionRepository sessionRepository,
            StoreRepository storeRepository,
            ProductRepository productRepository,
            AppNotificationRepository notificationRepository,
            AuditLogService auditLogService
    ) {
        this.deletionRepository = deletionRepository;
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.storeRepository = storeRepository;
        this.productRepository = productRepository;
        this.notificationRepository = notificationRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public Map<String, Object> submitRequest(UserAccount user, String reason) {
        if (hasRole(user, "SUPER_ADMIN")) {
            throw new BadRequestException("Super Admin accounts cannot submit self-deletion requests");
        }
        if (deletionRepository.findFirstByUserIdAndStatusIgnoreCaseOrderByCreatedAtDesc(user.getId(), "PENDING").isPresent()) {
            throw new ConflictException("An account deletion request is already pending review");
        }
        AccountDeletionRequest req = new AccountDeletionRequest();
        req.setUser(user);
        req.setAccountType(resolveAccountType(user));
        req.setReason(reason != null ? reason.trim() : null);
        req.setStatus("PENDING");
        AccountDeletionRequest saved = deletionRepository.save(req);
        auditLogService.record("ACCOUNT_DELETION_REQUESTED", "USER", String.valueOf(user.getId()), null, req.getReason());
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> currentStatus(UserAccount user) {
        return deletionRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId())
                .map(this::toDto)
                .orElseGet(() -> Map.of(
                        "userId", user.getId(),
                        "email", user.getEmail(),
                        "accountType", resolveAccountType(user),
                        "status", "NONE"
                ));
    }

    @Transactional(readOnly = true)
    public String latestStatusLabel(Long userId) {
        return deletionRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)
                .map(AccountDeletionRequest::getStatus)
                .orElse("NONE");
    }

    @Transactional
    public Map<String, Object> cancelPending(UserAccount user) {
        AccountDeletionRequest pending = deletionRepository
                .findFirstByUserIdAndStatusIgnoreCaseOrderByCreatedAtDesc(user.getId(), "PENDING")
                .orElseThrow(() -> new ResourceNotFoundException("No pending account deletion request found"));
        pending.setStatus("CANCELLED");
        AccountDeletionRequest saved = deletionRepository.save(pending);
        auditLogService.record("ACCOUNT_DELETION_CANCELLED", "USER", String.valueOf(user.getId()), null, null);
        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listRequests(String status, String accountType) {
        List<AccountDeletionRequest> list = (status == null || status.isBlank())
                ? deletionRepository.findAllByOrderByCreatedAtDesc()
                : deletionRepository.findAllByStatusIgnoreCaseOrderByCreatedAtDesc(status.trim());
        return list.stream()
                .filter(req -> accountType == null || accountType.isBlank()
                        || accountType.trim().equalsIgnoreCase(req.getAccountType()))
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getRequest(Long id) {
        AccountDeletionRequest req = deletionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account deletion request not found: " + id));
        return toDto(req);
    }

    @Transactional
    public Map<String, Object> decide(Long id, String decisionStatus, String note) {
        String raw = decisionStatus == null ? "" : decisionStatus.trim().toUpperCase(Locale.ROOT);
        String normalized = switch (raw) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            default -> raw;
        };
        if (!Set.of("APPROVED", "REJECTED").contains(normalized)) {
            throw new BadRequestException("Unsupported deletion decision status: " + decisionStatus);
        }
        AccountDeletionRequest req = deletionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Account deletion request not found: " + id));
        if (!"PENDING".equalsIgnoreCase(req.getStatus())) {
            throw new ConflictException("Only pending deletion requests can be reviewed");
        }
        UserAccount reviewer = auditLogService.getCurrentUserOrNull();
        req.setStatus(normalized);
        req.setReviewNote(note != null ? note.trim() : null);
        req.setReviewedBy(reviewer != null ? reviewer.getEmail() : "system");
        req.setReviewedAt(Instant.now());

        if ("APPROVED".equals(normalized)) {
            softDeleteAccount(req.getUser(), note != null && !note.isBlank() ? note : req.getReason());
            auditLogService.record("ACCOUNT_DELETION_APPROVED", "USER", String.valueOf(req.getUser().getId()), null, req.getReviewNote());
        } else {
            AppNotification notification = new AppNotification();
            notification.setUserId(req.getUser().getId());
            notification.setTitle("Account deletion request rejected");
            notification.setMessage(note == null || note.isBlank()
                    ? "Your account deletion request was rejected by administrator."
                    : note.trim());
            notification.setType("ACCOUNT");
            notificationRepository.save(notification);
            auditLogService.record("ACCOUNT_DELETION_REJECTED", "USER", String.valueOf(req.getUser().getId()), null, req.getReviewNote());
        }
        return toDto(deletionRepository.save(req));
    }

    @Transactional
    public void softDeleteAccount(UserAccount user, String reason) {
        if (hasRole(user, "SUPER_ADMIN")) {
            throw new BadRequestException("Super Admin accounts cannot be deleted");
        }
        UserAccount reviewer = auditLogService.getCurrentUserOrNull();
        user.setDeleted(true);
        user.setActive(false);
        user.setAccountStatus("DELETED");
        user.setApprovalReason(reason == null || reason.isBlank() ? "Account deleted" : reason.trim());
        user.setReviewedBy(reviewer != null ? reviewer.getEmail() : "system");
        user.setReviewedAt(Instant.now());
        userRepository.save(user);

        List<UserSession> sessions = sessionRepository.findAllByUserIdAndRevokedFalse(user.getId());
        for (UserSession session : sessions) {
            session.setRevoked(true);
        }
        if (!sessions.isEmpty()) {
            sessionRepository.saveAll(sessions);
        }

        if (hasRole(user, "VENDOR")) {
            for (Store store : user.getStores()) {
                store.setStatus("SUSPENDED");
                storeRepository.save(store);
                List<Product> products = productRepository.findAllByStoreIdOrderByNameAsc(store.getId());
                for (Product p : products) {
                    p.setActive(false);
                    p.setDeleted(true);
                }
                if (!products.isEmpty()) {
                    productRepository.saveAll(products);
                }
            }
        }

        deletionRepository.findFirstByUserIdAndStatusIgnoreCaseOrderByCreatedAtDesc(user.getId(), "PENDING")
                .ifPresent(pending -> {
                    pending.setStatus("APPROVED");
                    pending.setReviewNote(user.getApprovalReason());
                    pending.setReviewedBy(user.getReviewedBy());
                    pending.setReviewedAt(Instant.now());
                    deletionRepository.save(pending);
                });
    }

    private String resolveAccountType(UserAccount user) {
        if (hasRole(user, "VENDOR")) return "VENDOR";
        if (hasRole(user, "VENDOR_STAFF")) return "VENDOR_STAFF";
        if (hasRole(user, "CUSTOMER")) return "CUSTOMER";
        return user.getRoles().stream().findFirst().map(Role::getName).orElse("USER");
    }

    private boolean hasRole(UserAccount user, String roleName) {
        return user.getRoles().stream().anyMatch(role -> roleName.equalsIgnoreCase(role.getName()));
    }

    private Map<String, Object> toDto(AccountDeletionRequest req) {
        UserAccount user = req.getUser();
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", req.getId());
        dto.put("userId", user.getId());
        dto.put("fullName", user.getFullName());
        dto.put("email", user.getEmail());
        dto.put("accountType", req.getAccountType());
        dto.put("reason", req.getReason() == null ? "" : req.getReason());
        dto.put("status", req.getStatus());
        dto.put("reviewNote", req.getReviewNote() == null ? "" : req.getReviewNote());
        dto.put("reviewedBy", req.getReviewedBy() == null ? "" : req.getReviewedBy());
        dto.put("reviewedAt", req.getReviewedAt());
        dto.put("createdAt", req.getCreatedAt());
        return dto;
    }
}
