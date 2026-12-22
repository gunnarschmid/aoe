package com.nassoman.aoe.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.io.IOException;

/**
 * After a failed login, returns to the login page with {@code ?error}, or with
 * {@code ?disabled} for an account that is not enabled (UC-001 AF-2, UC-028 BR-06). For the
 * latter the username is kept in the HTTP session, so the login page can offer a new
 * confirmation link without putting the name into the URL.
 */
public class LoginFailureHandler implements AuthenticationFailureHandler {

    /** HTTP session attribute with the username of the disabled account. */
    public static final String DISABLED_USERNAME = LoginFailureHandler.class.getName() + ".disabledUsername";

    private final RedirectStrategy redirect = new DefaultRedirectStrategy();

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        if (exception instanceof DisabledException) {
            request.getSession().setAttribute(DISABLED_USERNAME, request.getParameter("username"));
            redirect.sendRedirect(request, response, "/login?disabled");
        } else {
            redirect.sendRedirect(request, response, "/login?error");
        }
    }
}
