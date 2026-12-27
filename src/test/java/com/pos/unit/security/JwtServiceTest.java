package com.pos.unit.security;

import com.pos.security.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pos.entity.Role;
import com.pos.entity.UserAccount;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    @Test
    void generateAndValidateTokenRoundTrip() {
        JwtService jwtService = new JwtService("test-secret-key-for-pos-unit-tests-2026", 3600, new ObjectMapper());
        UserAccount user = new UserAccount();
        user.setId(42L);
        user.setEmail("cashier@pos.local");
        Role role = new Role();
        role.setName("CASHIER");
        user.setRoles(Set.of(role));

        String token = jwtService.generateAccessToken(user);
        Optional<Map<String, Object>> claims = jwtService.parseAndValidate(token);

        assertThat(claims).isPresent();
        assertThat(claims.get().get("sub")).isEqualTo("cashier@pos.local");
        assertThat(((Number) claims.get().get("uid")).longValue()).isEqualTo(42L);
        assertThat(jwtService.getAccessTokenTtlSeconds()).isEqualTo(3600);
    }

    @Test
    void parseAndValidateRejectsTamperedOrExpiredToken() {
        JwtService jwtService = new JwtService("test-secret-key-for-pos-unit-tests-2026", 3600, new ObjectMapper());
        UserAccount user = new UserAccount();
        user.setId(1L);
        user.setEmail("admin@pos.local");
        String token = jwtService.generateAccessToken(user);

        assertThat(jwtService.parseAndValidate(token + "tampered")).isEmpty();
        assertThat(jwtService.parseAndValidate("invalid.token")).isEmpty();

        JwtService expiredJwtService = new JwtService("test-secret-key-for-pos-unit-tests-2026", -10, new ObjectMapper());
        String expiredToken = expiredJwtService.generateAccessToken(user);
        assertThat(expiredJwtService.parseAndValidate(expiredToken)).isEmpty();
    }
}
