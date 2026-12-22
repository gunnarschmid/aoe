package com.nassoman.aoe.registration;

/**
 * Outcome of opening a confirmation link (UC-028 Main Flow step 9, AF-8, AF-9).
 */
public enum ConfirmationResult {
    CONFIRMED,
    ALREADY_CONFIRMED,
    EXPIRED,
    INVALID
}
