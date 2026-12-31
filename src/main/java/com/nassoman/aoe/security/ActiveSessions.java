package com.nassoman.aoe.security;

import com.nassoman.aoe.model.user.AppUser;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps track of the open HTTP sessions, so that all sessions of one account can be ended,
 * for example after its password was reset (UC-030 BR-07).
 * <p>
 * Spring Boot registers this bean with the servlet container as a session listener. The
 * sessions are held by identity: Spring Security changes the session id at login, but not
 * the session object. Ending a session invalidates it; Vaadin then treats the next request
 * of that browser like an expired session and reloads the page, which leads to the login.
 */
@Component
public class ActiveSessions implements HttpSessionListener {

    private final Set<HttpSession> sessions = ConcurrentHashMap.newKeySet();

    @Override
    public void sessionCreated(HttpSessionEvent event) {
        sessions.add(event.getSession());
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        sessions.remove(event.getSession());
    }

    /**
     * Ends every session that is logged in as the given user, regardless of the case of
     * the username.
     *
     * @return the number of ended sessions
     */
    public int endSessionsOf(String username) {
        return endSessionsOf(username, null);
    }

    /**
     * UC-037 BR-03: as {@link #endSessionsOf(String)}, but keeps the session with the given id,
     * the one that made the change.
     *
     * @param keptSessionId the id of the session to keep, or null to end all
     * @return the number of ended sessions
     */
    public int endSessionsOf(String username, String keptSessionId) {
        String key = AppUser.usernameKey(username);
        int ended = 0;
        for (HttpSession session : sessions) {
            String loggedIn;
            try {
                loggedIn = loggedInUsername(session);
            } catch (IllegalStateException alreadyInvalid) {
                sessions.remove(session);
                continue;
            }
            if (loggedIn != null && Objects.equals(AppUser.usernameKey(loggedIn), key)
                    && !Objects.equals(idOf(session), keptSessionId)) {
                try {
                    session.invalidate();
                    ended++;
                } catch (IllegalStateException alreadyInvalid) {
                    // Ended in the meantime.
                }
                sessions.remove(session);
            }
        }
        return ended;
    }

    private static String idOf(HttpSession session) {
        try {
            return session.getId();
        } catch (IllegalStateException alreadyInvalid) {
            return null;
        }
    }

    private static String loggedInUsername(HttpSession session) {
        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (context instanceof SecurityContext securityContext) {
            Authentication authentication = securityContext.getAuthentication();
            if (authentication != null && authentication.isAuthenticated()) {
                return authentication.getName();
            }
        }
        return null;
    }
}
