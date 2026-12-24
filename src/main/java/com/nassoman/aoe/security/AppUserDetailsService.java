package com.nassoman.aoe.security;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

/**
 * Loads accounts from {@code app_user} for login.
 * <p>
 * The username is matched regardless of case (UC-028 BR-01). An account that is not
 * enabled, for example because its email is not yet confirmed, cannot log in
 * (UC-028 BR-06). The role becomes the authority {@code ROLE_USER} or {@code ROLE_ADMIN}.
 * <p>
 * Not a Spring bean: only the login's authentication provider uses it
 * ({@link SecurityConfiguration}), which checks the password before the account status
 * (UC-001 BR-05).
 */
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository users;

    public AppUserDetailsService(AppUserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        AppUser user = users.findByUsernameKey(AppUser.usernameKey(username))
                .filter(u -> !u.isAnonymized()) // UC-032 BR-07: as if it did not exist
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
        return User.withUsername(user.getUsername())
                .password(user.getPasswordHash())
                .roles(user.getRole().name())
                .disabled(!user.isEnabled())
                .build();
    }
}
