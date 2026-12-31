package com.nassoman.aoe.security;

import com.nassoman.aoe.repository.user.AppUserRepository;
import com.vaadin.flow.spring.security.VaadinSecurityConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security setup for the Vaadin application (UC-001, UC-028, UC-030).
 * <p>
 * Form login through {@link LoginView}; accounts come from the database
 * ({@link AppUserDetailsService}). Vaadin denies every view unless the view allows it
 * with an access annotation ({@code @AnonymousAllowed}, {@code @PermitAll},
 * {@code @RolesAllowed("ADMIN")}).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    /**
     * Icons that browsers fetch on their own, such as Safari's touch icons, and the app's own
     * icons (Application.configurePage), which the login page shows too. They are public,
     * so a missing one is a plain 404: otherwise the request is sent to the login page and
     * remembered as the page to show after login (UC-001 Main Flow step 6).
     */
    static final String[] BROWSER_ICONS = {"/apple-touch-icon*", "/favicon.ico", "/icons/**"};

    /** The web fonts of the theme (styles.css): the public pages need them too. */
    static final String FONTS = "/fonts/**";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // Before the Vaadin configurer, which ends the rules with "any other request".
        http.authorizeHttpRequests(auth -> auth.requestMatchers(BROWSER_ICONS).permitAll()
                .requestMatchers(FONTS).permitAll());
        http.with(VaadinSecurityConfigurer.vaadin(), configurer -> configurer
                // After a logout: the login page with its note (UC-009 Main Flow step 3).
                .loginView(LoginView.class, "/login?" + LoginView.LOGGED_OUT)
                .failureHandler(new LoginFailureHandler()));
        return http.build();
    }

    /**
     * Checks the password before the account status (UC-001 BR-05).
     * <p>
     * Spring's default checks whether an account is disabled before it checks the password,
     * so a wrong password for a disabled account would be answered with "disabled": the login
     * page would reveal that the username exists and whether its email is confirmed. Here a
     * wrong password always fails as bad credentials, like an unknown username, and the
     * account status is checked only after the password matched.
     */
    @Bean
    AuthenticationProvider authenticationProvider(AppUserRepository users, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(new AppUserDetailsService(users));
        provider.setPasswordEncoder(passwordEncoder);
        provider.setPreAuthenticationChecks(user -> {
            // Nothing before the password check.
        });
        provider.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return provider;
    }

    /**
     * Hashes new passwords with BCrypt and stores them with an {@code {bcrypt}} prefix,
     * so the algorithm can be changed later without invalidating existing hashes.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
