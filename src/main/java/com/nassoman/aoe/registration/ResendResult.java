package com.nassoman.aoe.registration;

/**
 * Outcome of "Send again" (UC-028 AF-7).
 */
public enum ResendResult {
    SENT,
    /** BR-09: at most once per minute and five times per day. */
    RATE_LIMITED,
    /** AF-6: the mail server rejected the message or could not be reached. */
    MAIL_FAILED
}
