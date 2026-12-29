package com.nassoman.aoe.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.authentication.event.LogoutSuccessEvent;
import org.springframework.stereotype.Component;

/**
 * Logs logins and logouts (UC-001, UC-009). Spring Security publishes the events: a login
 * through the authentication manager, a logout through the logout handlers that Vaadin's
 * {@code AuthenticationContext.logout()} runs.
 */
@Component
class AuthenticationLog {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationLog.class);

    @EventListener
    void loggedIn(AuthenticationSuccessEvent event) {
        log.info("User {} logged in", event.getAuthentication().getName());
    }

    @EventListener
    void loggedOut(LogoutSuccessEvent event) {
        log.info("User {} logged out", event.getAuthentication().getName());
    }
}
