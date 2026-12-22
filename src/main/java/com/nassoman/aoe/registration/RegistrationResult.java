package com.nassoman.aoe.registration;

import java.util.Map;

/**
 * Outcome of a sign-up attempt (UC-028).
 */
public sealed interface RegistrationResult {

    /** The form fields of the sign-up page. */
    enum Field { USERNAME, EMAIL, PASSWORD, REPEATED_PASSWORD }

    /** Registration is closed (AF-1). */
    record Closed() implements RegistrationResult {
    }

    /** One or more fields are invalid (AF-3, AF-4); the message per field. */
    record Invalid(Map<Field, String> errors) implements RegistrationResult {
    }

    /** The visitor goes on to "Check your inbox" (Main Flow step 7, AF-5, AF-6). */
    record Submitted(PendingRegistration pending) implements RegistrationResult {
    }
}
