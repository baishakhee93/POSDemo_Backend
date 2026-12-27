package com.pos.repository;

import com.pos.entity.DevicePushToken;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface DevicePushTokenRepository extends JpaRepository<DevicePushToken, Long> {
    Optional<DevicePushToken> findByToken(String token);
}
