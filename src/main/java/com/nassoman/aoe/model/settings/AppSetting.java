package com.nassoman.aoe.model.settings;

import com.nassoman.aoe.model.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.Hibernate;

import java.time.Instant;
import java.util.Objects;

/**
 * An application setting that an admin changes at runtime, e.g. whether registration is
 * open (UC-028 AF-10). Values are text; booleans are {@code true} / {@code false}.
 */
@Entity
@Table(name = "app_setting")
public class AppSetting {

    /** Whether visitors may create player accounts (UC-028). */
    public static final String REGISTRATION_OPEN = "REGISTRATION_OPEN";

    @Id
    @Column(name = "setting_key", nullable = false, length = 50)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, length = 255)
    private String settingValue;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_user_id")
    private AppUser updatedBy;

    protected AppSetting() {
        // for JPA
    }

    public AppSetting(String settingKey, String settingValue) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
    }

    public String getSettingKey() {
        return settingKey;
    }

    public String getSettingValue() {
        return settingValue;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public AppUser getUpdatedBy() {
        return updatedBy;
    }

    /** Changes the value and records who changed it and when. */
    public void update(String value, AppUser by, Instant at) {
        this.settingValue = value;
        this.updatedBy = by;
        this.updatedAt = at;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || Hibernate.getClass(this) != Hibernate.getClass(o)) {
            return false;
        }
        return Objects.equals(settingKey, ((AppSetting) o).settingKey);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(settingKey);
    }
}
