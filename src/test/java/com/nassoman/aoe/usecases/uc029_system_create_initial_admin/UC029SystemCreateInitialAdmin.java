package com.nassoman.aoe.usecases.uc029_system_create_initial_admin;

import com.nassoman.aoe.account.DatabaseInfo;
import com.nassoman.aoe.account.InitialAdminConfigurationException;
import com.nassoman.aoe.account.InitialAdminOutcome;
import com.nassoman.aoe.account.InitialAdminRunner;
import com.nassoman.aoe.account.InitialAdminService;
import com.nassoman.aoe.account.InitialAdminSettings;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

/**
 * UC-029: System Creates the Initial Admin Account
 * (spec/use-cases/use-case-029-system-create-initial-admin.md).
 */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class UC029SystemCreateInitialAdmin {

    private static final String PASSWORD = "correct-horse-battery";
    private static final ApplicationArguments NO_ARGS = new DefaultApplicationArguments();

    @Autowired WebApplicationContext context;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired InitialAdminRunner runner;
    @MockitoSpyBean InitialAdminService service;
    @MockitoSpyBean DatabaseInfo databaseInfo;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        users.deleteAll();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_createsAdminFromVariablesWhoCanLogIn(CapturedOutput output) throws Exception {
        var outcome = service.ensureInitialAdmin(settings("Gunnar", " Gunnar@Example.ORG ", PASSWORD), false);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.CREATED);
        assertThat(users.findAll()).singleElement().satisfies(admin -> {
            assertThat(admin.getUsername()).isEqualTo("Gunnar");
            assertThat(admin.getEmail()).isEqualTo("gunnar@example.org");
            assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
            assertThat(admin.isEnabled()).isTrue();
            assertThat(passwordEncoder.matches(PASSWORD, admin.getPasswordHash())).isTrue();
            assertThat(admin.getCreatedAt()).isNotNull();
            // The configured address counts as confirmed (UC-028 BR-06, UC-030 BR-06).
            assertThat(admin.getEmailConfirmedAt()).isEqualTo(admin.getCreatedAt());
        });
        assertThat(output).contains("Initial admin account 'Gunnar' created");

        // Step 7: the operator can log in immediately.
        mvc.perform(formLogin().user("Gunnar").password(PASSWORD))
                .andExpect(authenticated().withUsername("Gunnar").withRoles("ADMIN"));
    }

    @Test
    void mainFlow_runnerReadsTheBoundSettingsAtStartup() {
        // The test configuration sets no aoe.admin.* values and switches the dev admin off,
        // so the startup run is AF-2.
        runner.run(NO_ARGS);

        assertThat(users.count()).isZero();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_adminExists_variablesIgnoredAndHintLogged(CapturedOutput output) {
        AppUser existing = users.save(account("boss", "boss@example.org", Role.ADMIN));

        var outcome = service.ensureInitialAdmin(settings("Gunnar", "gunnar@example.org", PASSWORD), false);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.ADMIN_EXISTS);
        assertThat(users.findAll()).singleElement().extracting(AppUser::getId).isEqualTo(existing.getId());
        assertThat(output).contains("are ignored and can be removed");
    }

    @Test
    void af1_adminExists_noHintWithoutVariables(CapturedOutput output) {
        users.save(account("boss", "boss@example.org", Role.ADMIN));

        var outcome = service.ensureInitialAdmin(InitialAdminSettings.NONE, true);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.ADMIN_EXISTS);
        assertThat(users.count()).isEqualTo(1);
        assertThat(output).doesNotContain("can be removed");
    }

    @Test
    void af2_noVariables_nothingCreatedAndWarningLogged(CapturedOutput output) {
        var outcome = service.ensureInitialAdmin(InitialAdminSettings.NONE, false);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.NOT_CONFIGURED);
        assertThat(users.count()).isZero();
        assertThat(output).contains("No admin account exists. Set AOE_ADMIN_USERNAME, AOE_ADMIN_EMAIL and "
                + "AOE_ADMIN_PASSWORD and restart to create one.");
    }

    @Test
    void af2_blankVariablesCountAsNotSet() {
        var outcome = service.ensureInitialAdmin(settings(" ", "", null), false);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.NOT_CONFIGURED);
        assertThat(users.count()).isZero();
    }

    @Test
    void af3_incompleteVariables_startupStopsNamingTheMissingOnes() {
        assertThatThrownBy(() -> service.ensureInitialAdmin(settings("Gunnar", null, " "), false))
                .isInstanceOf(InitialAdminConfigurationException.class)
                .hasMessageContaining("AOE_ADMIN_EMAIL is not set")
                .hasMessageContaining("AOE_ADMIN_PASSWORD is not set")
                .message().doesNotContain("AOE_ADMIN_USERNAME");
        assertThat(users.count()).isZero();
    }

    @Test
    void af3_invalidValuesStopTheRunner() {
        var startup = runnerWith(settings("x", "no-email", "short"));

        // The runner passes the exception on, which makes Spring Boot stop the startup.
        assertThatThrownBy(() -> startup.run(NO_ARGS))
                .isInstanceOf(InitialAdminConfigurationException.class)
                .hasMessageContaining("AOE_ADMIN_USERNAME must be 3–20 characters")
                .hasMessageContaining("AOE_ADMIN_EMAIL is not a valid email address")
                .hasMessageContaining("AOE_ADMIN_PASSWORD must be at least 10 characters long")
                .message().doesNotContain("short");
        assertThat(users.count()).isZero();
    }

    @Test
    void af4_usernameUsedByPlayer_startupStopsAndPlayerUnchanged() {
        AppUser player = users.save(account("gunnar", "player@example.org", Role.PLAYER));

        assertThatThrownBy(() -> service.ensureInitialAdmin(settings("GUNNAR", "admin@example.org", PASSWORD), false))
                .isInstanceOf(InitialAdminConfigurationException.class)
                .hasMessageContaining("AOE_ADMIN_USERNAME is already used by another account");
        assertThat(users.findAll()).singleElement().satisfies(u -> {
            assertThat(u.getId()).isEqualTo(player.getId());
            assertThat(u.getRole()).isEqualTo(Role.PLAYER);
            assertThat(u.getUsername()).isEqualTo("gunnar");
        });
    }

    @Test
    void af4_emailUsedByPlayer_startupStops() {
        users.save(account("player", "gunnar@example.org", Role.PLAYER));

        assertThatThrownBy(() -> service.ensureInitialAdmin(settings("Gunnar", " Gunnar@EXAMPLE.org", PASSWORD), false))
                .isInstanceOf(InitialAdminConfigurationException.class)
                .hasMessageContaining("AOE_ADMIN_EMAIL is already used by another account");
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void af5_development_devAdminCreatedWhoCanLogIn(CapturedOutput output) throws Exception {
        var outcome = service.ensureInitialAdmin(InitialAdminSettings.NONE, true);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.DEV_ADMIN_CREATED);
        assertThat(users.findAll()).singleElement().satisfies(admin -> {
            assertThat(admin.getUsername()).isEqualTo("admin");
            assertThat(admin.getEmail()).isEqualTo("admin@localhost");
            assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
            assertThat(admin.isEnabled()).isTrue();
        });
        assertThat(output).contains("Development admin 'admin' created with password 'admin'. "
                + "Never use this in production.");
        mvc.perform(formLogin().user("admin").password("admin"))
                .andExpect(authenticated().withRoles("ADMIN"));
    }

    @Test
    void af5_variablesSetInDevelopment_variablesWin() {
        var outcome = service.ensureInitialAdmin(settings("Gunnar", "gunnar@example.org", PASSWORD), true);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.CREATED);
        assertThat(users.findAll()).singleElement().extracting(AppUser::getUsername).isEqualTo("Gunnar");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_existingAdminIsNeverChangedByTheVariables() {
        AppUser admin = users.save(account("Gunnar", "gunnar@example.org", Role.ADMIN));
        String hashBefore = admin.getPasswordHash();

        service.ensureInitialAdmin(settings("Gunnar", "new@example.org", "another-long-password"), false);

        AppUser after = users.findById(admin.getId()).orElseThrow();
        assertThat(after.getPasswordHash()).isEqualTo(hashBefore);
        assertThat(after.getEmail()).isEqualTo("gunnar@example.org");
        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void br02_valuesFollowTheSignUpRules() {
        assertRejected(settings("ab", "a@example.org", PASSWORD), "AOE_ADMIN_USERNAME must be 3–20 characters");
        assertRejected(settings("a".repeat(21), "a@example.org", PASSWORD), "AOE_ADMIN_USERNAME must be 3–20");
        assertRejected(settings("Gun nar", "a@example.org", PASSWORD), "AOE_ADMIN_USERNAME must be 3–20");
        assertRejected(settings("Gunnär", "a@example.org", PASSWORD), "AOE_ADMIN_USERNAME must be 3–20");
        assertRejected(settings("Gunnar", "not-an-email", PASSWORD), "AOE_ADMIN_EMAIL is not a valid email address");
        assertRejected(settings("Gunnar", "a@b@example.org", PASSWORD), "AOE_ADMIN_EMAIL is not a valid email address");
        assertRejected(settings("Gunnar", "a@example.org", "123456789"), "AOE_ADMIN_PASSWORD must be at least 10");
        assertThat(users.count()).isZero();

        // Limits: 3 and 20 characters, '-' and '_', 10-character password.
        assertThat(service.ensureInitialAdmin(settings("a-_", "a@example.org", "1234567890"), false))
                .isEqualTo(InitialAdminOutcome.CREATED);
        users.deleteAll();
        assertThat(service.ensureInitialAdmin(settings("A".repeat(20), "a@example.org", PASSWORD), false))
                .isEqualTo(InitialAdminOutcome.CREATED);
    }

    @Test
    void br03_passwordAndEmailNeverLoggedOrShown(CapturedOutput output) {
        service.ensureInitialAdmin(settings("Gunnar", "secret-address@example.org", PASSWORD), false);

        AppUser admin = users.findAll().getFirst();
        assertThat(admin.getPasswordHash()).startsWith("{bcrypt}$2").doesNotContain(PASSWORD);
        assertThat(output).doesNotContain(PASSWORD).doesNotContain("secret-address");

        users.deleteAll();
        assertThatThrownBy(() -> service.ensureInitialAdmin(settings("x", "secret-address@example.org", "short-pw"), false))
                .message().doesNotContain("short-pw").doesNotContain("secret-address");
    }

    @Test
    void br04_valuesComeFromTheEnvironmentVariables() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("env", Map.of(
                "AOE_ADMIN_USERNAME", "Gunnar",
                "AOE_ADMIN_EMAIL", "gunnar@example.org",
                "AOE_ADMIN_PASSWORD", PASSWORD)));
        var bound = new Binder(ConfigurationPropertySources.get(environment))
                .bind("aoe.admin", InitialAdminSettings.class).get();

        assertThat(bound).isEqualTo(settings("Gunnar", "gunnar@example.org", PASSWORD));
    }

    @Test
    void br04_noCommittedConfigurationSetsTheVariables() throws Exception {
        for (String file : new String[] {"application.properties", "application-prod.properties",
                "config/application.properties"}) {
            var properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource(file));
            assertThat(properties.stringPropertyNames()).as(file).noneMatch(name -> name.startsWith("aoe.admin."));
        }
    }

    @Test
    void br05_devAdminNeverCreatedOnMariaDb(CapturedOutput output) {
        doReturn(true).when(databaseInfo).isMariaDb();

        var outcome = service.ensureInitialAdmin(InitialAdminSettings.NONE, true);

        assertThat(outcome).isEqualTo(InitialAdminOutcome.NOT_CONFIGURED);
        assertThat(users.count()).isZero();
        assertThat(output).contains("never created on MariaDB");
    }

    @Test
    void br05_devAdminSwitchedOnInDevelopmentAndOffInProduction() throws Exception {
        assertThat(PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))
                .getProperty("aoe.dev-admin.enabled")).isEqualTo("true");
        assertThat(PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"))
                .getProperty("aoe.dev-admin.enabled")).isEqualTo("false");
        assertThat(databaseInfo.isMariaDb()).as("H2 in tests").isFalse();
    }

    @Test
    void br06_concurrentStart_secondInstanceAcceptsTheOtherAdmin() {
        // Another instance committed the admin between our check and our insert,
        // so our insert hits the unique username key.
        users.save(account("Gunnar", "gunnar@example.org", Role.ADMIN));
        doThrow(new DataIntegrityViolationException("uq_app_user_username_key"))
                .when(service).ensureInitialAdmin(any(), anyBoolean());

        runnerWith(settings("Gunnar", "gunnar@example.org", PASSWORD)).run(NO_ARGS);

        assertThat(users.count()).isEqualTo(1);
    }

    @Test
    void br06_otherIntegrityErrorsStillStopTheStartup() {
        doThrow(new DataIntegrityViolationException("something else"))
                .when(service).ensureInitialAdmin(any(), anyBoolean());

        assertThatThrownBy(() -> runner.run(NO_ARGS)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void br06_databaseRejectsASecondAccountWithTheSameUsername() {
        users.saveAndFlush(account("Gunnar", "gunnar@example.org", Role.ADMIN));

        assertThatThrownBy(() -> users.saveAndFlush(account("GUNNAR", "other@example.org", Role.ADMIN)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private InitialAdminRunner runnerWith(InitialAdminSettings settings) {
        return new InitialAdminRunner(service, users, settings, false);
    }

    private void assertRejected(InitialAdminSettings settings, String message) {
        assertThatThrownBy(() -> service.ensureInitialAdmin(settings, false))
                .isInstanceOf(InitialAdminConfigurationException.class)
                .hasMessageContaining(message);
    }

    private static InitialAdminSettings settings(String username, String email, String password) {
        return new InitialAdminSettings(username, email, password);
    }

    private AppUser account(String username, String email, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(role);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setCreatedAt(Instant.now());
        return user;
    }
}
