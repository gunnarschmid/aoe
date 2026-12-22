package com.nassoman.aoe.repository.settings;

import com.nassoman.aoe.model.settings.AppSetting;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Application settings, keyed by {@link AppSetting#getSettingKey()}.
 */
public interface AppSettingRepository extends JpaRepository<AppSetting, String> {
}
