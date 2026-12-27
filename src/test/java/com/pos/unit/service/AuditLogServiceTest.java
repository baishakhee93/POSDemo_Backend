package com.pos.unit.service;

import com.pos.service.*;

import com.pos.entity.AuditLog;
import com.pos.entity.UserAccount;
import com.pos.repository.AuditLogRepository;
import com.pos.repository.UserAccountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock private AuditLogRepository auditLogRepository;
    @Mock private UserAccountRepository userRepository;

    @InjectMocks
    private AuditLogService auditLogService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recordSavesAuditLogWithAuthenticatedUser() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin@pos.local", null, List.of())
        );
        UserAccount user = new UserAccount();
        user.setId(7L);
        user.setEmail("admin@pos.local");
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("admin@pos.local")).thenReturn(Optional.of(user));

        auditLogService.record("CREATE_SALE", "SALE", "10", 1L, "Created sale");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getUserId()).isEqualTo(7L);
        assertThat(captor.getValue().getUserEmail()).isEqualTo("admin@pos.local");
        assertThat(captor.getValue().getAction()).isEqualTo("CREATE_SALE");
    }

    @Test
    void getCurrentUserOrNullReturnsNullWhenUnauthenticated() {
        assertThat(auditLogService.getCurrentUserOrNull()).isNull();
    }
}
