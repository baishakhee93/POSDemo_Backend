package com.pos.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "device_push_tokens")
public class DevicePushToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;

    @Column(nullable = false, length = 30)
    private String platform;

    @Column(nullable = false, unique = true, length = 300)
    private String token;

    @Column(nullable = false, updatable = false)
    private Instant registeredAt;

    @PrePersist
    void onCreate() { this.registeredAt = Instant.now(); }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public Instant getRegisteredAt() { return registeredAt; }
}
