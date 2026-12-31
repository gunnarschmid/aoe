package com.nassoman.aoe.accounts;

import com.nassoman.aoe.i18n.Texts;

/**
 * What the admin can do with an account (UC-032 BR-03).
 */
public enum AccountAction {
    DISABLE,
    ENABLE,
    CONFIRM_EMAIL,
    RESEND_LINK,
    DELETE;

    /** In the language in effect (UC-036). */
    public String label() {
        return Texts.t("accounts.action." + name());
    }
}
