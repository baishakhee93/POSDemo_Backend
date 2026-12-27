package com.pos.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "app_settings", uniqueConstraints = @UniqueConstraint(columnNames = {"scopeKey", "settingKey"}))
public class AppSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String scopeKey; // GLOBAL, STORE_1, RECEIPT, PAYMENT, FEATURES

    @Column(nullable = false, length = 100)
    private String settingKey;

    @Column(length = 1000)
    private String settingValue;

    public Long getId() { return id; }
    public String getScopeKey() { return scopeKey; }
    public void setScopeKey(String scopeKey) { this.scopeKey = scopeKey; }
    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String settingKey) { this.settingKey = settingKey; }
    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
}
