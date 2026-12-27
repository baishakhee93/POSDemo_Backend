package com.pos.repository;

import com.pos.entity.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AppSettingRepository extends JpaRepository<AppSetting, Long> {
    List<AppSetting> findAllByScopeKey(String scopeKey);
    Optional<AppSetting> findByScopeKeyAndSettingKey(String scopeKey, String settingKey);
}
