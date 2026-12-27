package com.pos.unit.service;

import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import com.pos.service.AccountPasswordService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountPasswordServiceTest {

    private final AccountPasswordService service = new AccountPasswordService("test-secret-key-2026");
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    void applyChangeAndRevealPasswordWork() {
        UserAccount user = new UserAccount();
        service.applyPassword(user, "Initial@123", encoder);

        assertThat(encoder.matches("Initial@123", user.getPasswordHash())).isTrue();
        assertThat(user.getEncryptedPassword()).isNotBlank().isNotEqualTo("Initial@123");
        assertThat(service.revealPassword(user)).isEqualTo("Initial@123");

        service.changeOwnPassword(user, "Initial@123", "Updated@456", encoder);
        assertThat(encoder.matches("Updated@456", user.getPasswordHash())).isTrue();
        assertThat(service.revealPassword(user)).isEqualTo("Updated@456");

        assertThatThrownBy(() -> service.changeOwnPassword(user, "Wrong@999", "Other@111", encoder))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void revealPasswordReturnsEmptyWhenAbsentOrInvalid() {
        UserAccount user = new UserAccount();
        assertThat(service.revealPassword(user)).isEmpty();
        user.setEncryptedPassword("not-valid-base64!");
        assertThat(service.revealPassword(user)).isEmpty();
    }
}
