package com.nassoman.aoe.account;

/**
 * The initial admin cannot be created because the configuration is incomplete, invalid or
 * conflicts with an existing account (UC-029 AF-3, AF-4). Stops the application startup.
 * The message never contains the password.
 */
public class InitialAdminConfigurationException extends RuntimeException {

    public InitialAdminConfigurationException(String message) {
        super(message);
    }
}
