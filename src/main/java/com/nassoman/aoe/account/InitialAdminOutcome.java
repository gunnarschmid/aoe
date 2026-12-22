package com.nassoman.aoe.account;

/**
 * What the startup check for the initial admin did (UC-029).
 */
public enum InitialAdminOutcome {
    /** Main flow: the admin was created from the environment variables. */
    CREATED,
    /** AF-1: an admin already exists; nothing was changed. */
    ADMIN_EXISTS,
    /** AF-2: no admin exists and no variables are set. */
    NOT_CONFIGURED,
    /** AF-5: the development admin was created. */
    DEV_ADMIN_CREATED
}
