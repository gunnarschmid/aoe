package com.nassoman.aoe.accounts;

/**
 * What the admin can do with an account (UC-032 BR-03).
 */
public enum AccountAction {
    DISABLE("Disable"),
    ENABLE("Enable"),
    CONFIRM_EMAIL("Confirm email"),
    RESEND_LINK("Send confirmation link again"),
    DELETE("Delete");

    private final String label;

    AccountAction(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
