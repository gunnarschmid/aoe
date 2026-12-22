package com.nassoman.aoe.passwordreset;

import java.util.Map;

/**
 * Outcome of setting a new password with a reset link (UC-030 Main Flow step 10).
 */
public sealed interface PasswordResetResult {

    enum Field { PASSWORD, REPEATED_PASSWORD }

    /** AF-8: the new password breaks BR-05; nothing was changed. */
    record Invalid(Map<Field, String> errors) implements PasswordResetResult {
    }

    /** The link can no longer be used (AF-6, AF-7); nothing was changed. */
    record LinkProblem(LinkState state) implements PasswordResetResult {
    }

    /**
     * The password was changed. {@code accountActive} is false for an account an admin
     * disabled, which stays disabled (AF-9).
     */
    record Changed(boolean accountActive) implements PasswordResetResult {
    }
}
