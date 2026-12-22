package com.nassoman.aoe.settings;

import com.nassoman.aoe.model.settings.AppSetting;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.settings.AppSettingRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Settings that an admin changes at runtime (UC-028 AF-10).
 */
@Service
public class ApplicationSettingsService {

    private final AppSettingRepository settings;
    private final AppUserRepository users;
    private final Clock clock;

    public ApplicationSettingsService(AppSettingRepository settings, AppUserRepository users, Optional<Clock> clock) {
        this.settings = settings;
        this.users = users;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /**
     * Whether visitors may create accounts. Off if the setting is missing (UC-028 BR-11).
     */
    @Transactional(readOnly = true)
    public boolean isRegistrationOpen() {
        return settings.findById(AppSetting.REGISTRATION_OPEN)
                .map(setting -> Boolean.parseBoolean(setting.getSettingValue()))
                .orElse(false);
    }

    /**
     * Opens or closes registration; takes effect immediately.
     *
     * @param adminUsername the admin who changes it
     */
    @Transactional
    public void setRegistrationOpen(boolean open, String adminUsername) {
        AppUser admin = users.findByUsernameKey(AppUser.usernameKey(adminUsername)).orElse(null);
        AppSetting setting = settings.findById(AppSetting.REGISTRATION_OPEN)
                .orElseGet(() -> settings.save(new AppSetting(AppSetting.REGISTRATION_OPEN, "false")));
        setting.update(Boolean.toString(open), admin, Instant.now(clock));
    }
}
