package com.nassoman.aoe.account;

import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The initial admin account from the environment variables {@code AOE_ADMIN_USERNAME},
 * {@code AOE_ADMIN_EMAIL} and {@code AOE_ADMIN_PASSWORD} (UC-029). Blank values count as
 * not set.
 */
@ConfigurationProperties("aoe.admin")
public record InitialAdminSettings(String username, String email, String password) {

    public static final InitialAdminSettings NONE = new InitialAdminSettings(null, null, null);

    public boolean noneSet() {
        return StringUtils.isAllBlank(username, email, password);
    }

    public boolean anySet() {
        return !noneSet();
    }
}
