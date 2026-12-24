package com.nassoman.aoe.accounts;

import com.nassoman.aoe.model.user.AppUser;

import java.util.List;

/**
 * The status of an account as the admin sees it (UC-032 BR-02), and what can be done with it (BR-03).
 */
public enum AccountStatus {
    ACTIVE("Active"),
    AWAITING_CONFIRMATION("Awaiting confirmation"),
    DISABLED("Disabled"),
    ANONYMIZED("Anonymized");

    private final String label;

    AccountStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static AccountStatus of(AppUser user) {
        if (user.isAnonymized()) {
            return ANONYMIZED;
        }
        if (user.isEnabled()) {
            return ACTIVE;
        }
        return user.getEmailConfirmedAt() == null ? AWAITING_CONFIRMATION : DISABLED;
    }

    /** BR-03. */
    public List<AccountAction> actions() {
        return switch (this) {
            case ACTIVE -> List.of(AccountAction.DISABLE, AccountAction.DELETE);
            case DISABLED -> List.of(AccountAction.ENABLE, AccountAction.DELETE);
            case AWAITING_CONFIRMATION -> List.of(AccountAction.CONFIRM_EMAIL, AccountAction.RESEND_LINK, AccountAction.DELETE);
            case ANONYMIZED -> List.of();
        };
    }
}
