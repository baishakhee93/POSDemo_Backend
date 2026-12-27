package com.pos.service;

import com.pos.entity.AuditLog;
import com.pos.entity.UserAccount;
import com.pos.repository.AuditLogRepository;
import com.pos.repository.UserAccountRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserAccountRepository userRepository;

    public AuditLogService(AuditLogRepository auditLogRepository, UserAccountRepository userRepository) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void record(String action, String entityType, String entityId, Long storeId, String details) {
        AuditLog log = new AuditLog();
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setStoreId(storeId);
        log.setDetails(details);

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
            log.setUserEmail(auth.getName());
            userRepository.findByEmailIgnoreCaseAndDeletedFalse(auth.getName())
                    .map(UserAccount::getId)
                    .ifPresent(log::setUserId);
        }
        auditLogRepository.save(log);
    }

    public UserAccount getCurrentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        return userRepository.findByEmailIgnoreCaseAndDeletedFalse(auth.getName()).orElse(null);
    }
}
