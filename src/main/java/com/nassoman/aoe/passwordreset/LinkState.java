package com.nassoman.aoe.passwordreset;

/**
 * State of a password reset link when it is opened (UC-030 Main Flow step 8, AF-6, AF-7).
 */
public enum LinkState {
    /** The newest link of its account, unused and not expired. */
    VALID,
    /** The newest link of its account and unused, but older than its validity (AF-6). */
    EXPIRED,
    /** Used, replaced by a newer link, unknown or incomplete (AF-7). */
    INVALID
}
