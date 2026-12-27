package com.pos.unit.controller;

import com.pos.controller.*;

import com.pos.entity.Role;
import com.pos.entity.UserAccount;
import com.pos.entity.UserSession;
import com.pos.exception.BadRequestException;
import com.pos.repository.UserAccountRepository;
import com.pos.repository.UserSessionRepository;
import com.pos.security.JwtService;
import com.pos.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock private UserAccountRepository userRepository;
    @Mock private UserSessionRepository sessionRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private AuditLogService auditLogService;

    private AuthController controller;

    @BeforeEach
    void setUp() {
        controller = new AuthController(userRepository, sessionRepository, passwordEncoder, jwtService, auditLogService, 3600L);
    }

    @Test
    void loginRefreshAndVerifyPinWork() {
        Role r = new Role();
        r.setName("SUPER_ADMIN");
        UserAccount user = new UserAccount();
        user.setId(1L);
        user.setFullName("Admin");
        user.setEmail("admin@pos.local");
        user.setPasswordHash("hashed");
        user.setPinHash("pin-hash");
        user.setActive(true);
        user.setRoles(Set.of(r));

        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("admin@pos.local")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Admin@123", "hashed")).thenReturn(true);
        when(jwtService.generateAccessToken(user)).thenReturn("jwt-token");
        when(jwtService.getAccessTokenTtlSeconds()).thenReturn(3600L);

        var loginRes = controller.login(new AuthController.LoginRequest("admin@pos.local", "Admin@123", "POS"));
        assertThat(loginRes).containsEntry("accessToken", "jwt-token");
        verify(sessionRepository).save(any(UserSession.class));

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("1234", "pin-hash")).thenReturn(true);
        var pinRes = controller.verifyPin(new AuthController.PinVerifyRequest(1L, "1234"));
        assertThat(pinRes).containsEntry("verified", true);

        UserSession sess = new UserSession();
        sess.setUser(user);
        sess.setRefreshToken("ref-1");
        sess.setExpiresAt(Instant.now().plusSeconds(600));
        when(sessionRepository.findByRefreshTokenAndRevokedFalse("ref-1")).thenReturn(Optional.of(sess));
        var refRes = controller.refresh(new AuthController.RefreshRequest("ref-1"));
        assertThat(refRes).containsEntry("accessToken", "jwt-token");
    }

    @Test
    void loginRejectsWrongPassword() {
        when(userRepository.findByEmailIgnoreCaseAndDeletedFalse("bad@pos.local")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> controller.login(new AuthController.LoginRequest("bad@pos.local", "x", null)))
                .isInstanceOf(BadRequestException.class);
    }
}
