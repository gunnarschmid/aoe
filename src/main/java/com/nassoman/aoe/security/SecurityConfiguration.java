package com.nassoman.aoe.security;

import com.vaadin.flow.spring.security.VaadinSecurityConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security setup for the Vaadin application (UC-001, UC-028).
 * <p>
 * Form login through {@link LoginView}; accounts come from the database
 * ({@link AppUserDetailsService}). Vaadin denies every view unless the view allows it
 * with an access annotation ({@code @AnonymousAllowed}, {@code @PermitAll},
 * {@code @RolesAllowed("ADMIN")}).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.with(VaadinSecurityConfigurer.vaadin(), configurer -> configurer
                .loginView(LoginView.class)
                .failureHandler(new LoginFailureHandler()));
        return http.build();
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
