package com.nassoman.aoe.account;

import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Runs the initial-admin check once at startup (UC-029). An
 * {@link InitialAdminConfigurationException} stops the startup (AF-3, AF-4).
 */
@Component
@EnableConfigurationProperties(InitialAdminSettings.class)
public class InitialAdminRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdminRunner.class);

    private final InitialAdminService service;
    private final AppUserRepository users;
    private final InitialAdminSettings settings;
    private final boolean devAdminEnabled;

    public InitialAdminRunner(InitialAdminService service, AppUserRepository users, InitialAdminSettings settings,
                              @Value("${aoe.dev-admin.enabled:false}") boolean devAdminEnabled) {
        this.service = service;
        this.users = users;
        this.settings = settings;
        this.devAdminEnabled = devAdminEnabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            service.ensureInitialAdmin(settings, devAdminEnabled);
        } catch (DataIntegrityViolationException e) {
            // Another instance created the admin at the same time (BR-06).
            if (!users.existsByRole(Role.ADMIN)) {
                throw e;
            }
            log.info("The initial admin account was created by another instance.");
        }
    }
}
