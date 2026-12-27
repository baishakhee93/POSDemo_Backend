package com.pos.service;

import com.pos.entity.UserAccount;
import com.pos.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class AccountPasswordService {

    private static final String DEFAULT_SECRET = "dev-only-super-secret-pos-signing-key-change-in-production-2026";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecretKeySpec keySpec;
    private final SecureRandom secureRandom = new SecureRandom();

    public AccountPasswordService(@Value("${pos.jwt.secret:" + DEFAULT_SECRET + "}") String secret) {
        this.keySpec = deriveKey(secret == null || secret.isBlank() ? DEFAULT_SECRET : secret);
    }

    /**
     * Hashes the password with PasswordEncoder and stores an encrypted copy for Super Admin inspection.
     */
    public void applyPassword(UserAccount user, String rawPassword, PasswordEncoder passwordEncoder) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new BadRequestException("Password must not be blank");
        }
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setEncryptedPassword(encrypt(rawPassword));
    }

    /**
     * Verifies the current password and updates the user's password.
     */
    public void changeOwnPassword(
            UserAccount user,
            String currentPassword,
            String newPassword,
            PasswordEncoder passwordEncoder
    ) {
        if (currentPassword == null || currentPassword.isBlank()
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        applyPassword(user, newPassword, passwordEncoder);
    }

    /**
     * Decrypts the stored encrypted password copy, or returns empty string if unavailable.
     */
    public String revealPassword(UserAccount user) {
        if (user == null || user.getEncryptedPassword() == null || user.getEncryptedPassword().isBlank()) {
            return "";
        }
        try {
            byte[] combined = Base64.getDecoder().decode(user.getEncryptedPassword());
            if (combined.length <= GCM_IV_LENGTH) {
                return "";
            }
            byte[] iv = new byte[GCM_IV_LENGTH];
            byte[] ciphertext = new byte[combined.length - GCM_IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH);
            System.arraycopy(combined, GCM_IV_LENGTH, ciphertext, 0, ciphertext.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            return "";
        }
    }

    private String encrypt(String plaintext) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(ciphertext, 0, combined, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt password", ex);
        }
    }

    private static SecretKeySpec deriveKey(String secret) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(hash, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize password encryption key", ex);
        }
    }
}
