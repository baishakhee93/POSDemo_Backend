package com.pos.unit.security;

import com.pos.security.*;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigTest {

    @Test
    void passwordEncoderHashesAndVerifiesPasswords() {
        SecurityConfig config = new SecurityConfig(Mockito.mock(JwtAuthenticationFilter.class));

        PasswordEncoder encoder = config.passwordEncoder();
        String hash = encoder.encode("Admin@123");

        assertThat(hash).isNotEqualTo("Admin@123");
        assertThat(encoder.matches("Admin@123", hash)).isTrue();
        assertThat(encoder.matches("wrong", hash)).isFalse();
    }
}
