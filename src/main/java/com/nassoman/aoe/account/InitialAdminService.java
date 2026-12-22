package com.nassoman.aoe.account;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Creates the first admin account at startup while none exists (UC-029).
 */
@Service
public class InitialAdminService {

    static final String DEV_ADMIN_USERNAME = "admin";
    static final String DEV_ADMIN_PASSWORD = "admin";
    static final String DEV_ADMIN_EMAIL = "admin@localhost";

    private static final Logger log = LoggerFactory.getLogger(InitialAdminService.class);

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AccountRules rules;
    private final DatabaseInfo databaseInfo;
    private final Clock clock;

    public InitialAdminService(AppUserRepository users, PasswordEncoder passwordEncoder, AccountRules rules,
                               DatabaseInfo databaseInfo, Optional<Clock> clock) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.rules = rules;
        this.databaseInfo = databaseInfo;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /**
     * Creates the initial admin if no admin exists. Checking and creating run in one
     * transaction (BR-06).
     *
     * @param settings         the values of the environment variables
     * @param devAdminEnabled  whether the development admin may be created (BR-05)
     * @throws InitialAdminConfigurationException if the values are incomplete or invalid
     *                                            (AF-3) or already used (AF-4)
     */
    @Transactional
    public InitialAdminOutcome ensureInitialAdmin(InitialAdminSettings settings, boolean devAdminEnabled) {
        if (users.existsByRole(Role.ADMIN)) {
            if (settings.anySet()) {
                log.info("An admin account exists; AOE_ADMIN_USERNAME, AOE_ADMIN_EMAIL and AOE_ADMIN_PASSWORD "
                        + "are ignored and can be removed.");
            }
            return InitialAdminOutcome.ADMIN_EXISTS;
        }
        if (settings.noneSet()) {
            return devAdminEnabled ? createDevAdmin() : notConfigured();
        }
        validate(settings);
        createAdmin(settings.username(), settings.email(), settings.password());
        log.info("Initial admin account '{}' created.", settings.username());
        return InitialAdminOutcome.CREATED;
    }

    private InitialAdminOutcome createDevAdmin() {
        if (databaseInfo.isMariaDb()) {
            log.warn("The development admin is switched on but is never created on MariaDB.");
            return notConfigured();
        }
        createAdmin(DEV_ADMIN_USERNAME, DEV_ADMIN_EMAIL, DEV_ADMIN_PASSWORD);
        log.warn("Development admin '{}' created with password '{}'. Never use this in production.",
                DEV_ADMIN_USERNAME, DEV_ADMIN_PASSWORD);
        return InitialAdminOutcome.DEV_ADMIN_CREATED;
    }

    private InitialAdminOutcome notConfigured() {
        log.warn("No admin account exists. Set AOE_ADMIN_USERNAME, AOE_ADMIN_EMAIL and AOE_ADMIN_PASSWORD "
                + "and restart to create one.");
        return InitialAdminOutcome.NOT_CONFIGURED;
    }

    private void validate(InitialAdminSettings settings) {
        List<String> problems = new ArrayList<>();
        check(problems, "AOE_ADMIN_USERNAME", settings.username(), rules.usernameProblem(settings.username()));
        check(problems, "AOE_ADMIN_EMAIL", settings.email(), rules.emailProblem(settings.email()));
        check(problems, "AOE_ADMIN_PASSWORD", settings.password(), rules.passwordProblem(settings.password()));
        if (!problems.isEmpty()) {
            throw new InitialAdminConfigurationException(
                    "Cannot create the initial admin account: " + String.join("; ", problems) + ".");
        }
        if (users.existsByUsernameKey(AppUser.usernameKey(settings.username()))) {
            throw new InitialAdminConfigurationException("Cannot create the initial admin account: "
                    + "AOE_ADMIN_USERNAME is already used by another account.");
        }
        if (users.existsByEmail(AppUser.normalizeEmail(settings.email()))) {
            throw new InitialAdminConfigurationException("Cannot create the initial admin account: "
                    + "AOE_ADMIN_EMAIL is already used by another account.");
        }
    }

    private static void check(List<String> problems, String variable, String value, Optional<String> problem) {
        if (StringUtils.isBlank(value)) {
            problems.add(variable + " is not set");
        } else {
            problem.ifPresent(p -> problems.add(variable + " " + p));
        }
    }

    private void createAdmin(String username, String email, String password) {
        AppUser admin = new AppUser();
        admin.setUsername(username);
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        Instant now = Instant.now(clock);
        admin.setCreatedAt(now);
        // The operator configured the address; there is no confirmation link to wait for.
        admin.setEmailConfirmedAt(now);
        users.saveAndFlush(admin);
    }
}
