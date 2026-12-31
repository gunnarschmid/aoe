package com.nassoman.aoe.usecases.uc001_player_login;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.settings.AppSetting;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.passwordreset.ForgotPasswordView;
import com.nassoman.aoe.registration.RegisterView;
import com.nassoman.aoe.repository.settings.AppSettingRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.security.LoginFailureHandler;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.settings.AdminSettingsView;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * UC-001: Player Login (spec/use-cases/use-case-001-player-login.md).
 */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@WithAnonymousUser
class UC001PlayerLogin extends SpringBrowserlessTest {

    private static final String PASSWORD = "correct-horse-battery";

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    @Autowired RecordingMailer mailer;
    @Autowired AppUserRepository users;
    @Autowired EmailConfirmationRepository confirmations;
    @Autowired PasswordResetRepository resets;
    @Autowired AppSettingRepository settings;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired WebApplicationContext context;
    @Value("${server.servlet.session.timeout}") Duration sessionTimeout;

    @BeforeEach
    void setUp() {
        resets.deleteAll();
        confirmations.deleteAll();
        users.deleteAll();
        mailer.reset();
        setRegistrationOpen(false);
        users.save(account("Sunfire", "sunfire@example.org", Role.USER, true, true));
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_loginPageThenStartPage() throws Exception {
        // 1. Login page
        navigate(LoginView.class);
        LoginForm login = $(LoginForm.class).single();
        assertThat(login.getAction()).isEqualTo("login");
        assertThat(login.isForgotPasswordButtonVisible()).isTrue();
        assertThat(i18n(login, "form", "forgotPassword")).isEqualTo("Forgot password?");
        assertThat(login.isError()).isFalse();

        // 2.–6. Credentials checked, session created, start page shown
        MockHttpSession session = new MockHttpSession();
        MvcResult result = logIn("Sunfire", PASSWORD, session);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/");
        assertThat(loggedInAs(session)).isEqualTo("Sunfire");
    }

    @Test
    void mainFlow_returnsToTheRequestedPage() throws Exception {
        users.save(account("Boss", "boss@example.org", Role.ADMIN, true, true));
        MockHttpSession session = new MockHttpSession();

        MvcResult denied = mvc().perform(get("/admin/settings").session(session)).andReturn();
        assertThat(denied.getResponse().getRedirectedUrl()).endsWith("/login");

        MvcResult result = logIn("Boss", PASSWORD, session);
        assertThat(result.getResponse().getRedirectedUrl()).contains("/admin/settings");
    }

    @Test
    void mainFlow_iconsTheBrowserFetchesAreNotTheRequestedPage() throws Exception {
        users.save(account("Boss", "boss@example.org", Role.ADMIN, true, true));
        MockHttpSession session = new MockHttpSession();

        // Safari fetches these by itself while the login page is open, and the app's own icons
        // show on the login page too (Application.configurePage). They pass security
        // (behind it MockMvc has no Vaadin servlet to answer with 404) and are not remembered.
        for (String icon : new String[] {"/apple-touch-icon.png", "/apple-touch-icon-precomposed.png", "/favicon.ico",
                "/icons/favicon.svg", "/icons/apple-touch-icon.png"}) {
            assertThatThrownBy(() -> mvc().perform(get(icon).session(session)))
                    .as(icon + " is not sent to the login page").hasMessageContaining("springServlet");
        }
        assertThat(session.getAttribute("SPRING_SECURITY_SAVED_REQUEST")).isNull();

        MvcResult result = logIn("Boss", PASSWORD, session);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_invalidCredentials_sameErrorForWrongPasswordAndUnknownUser() throws Exception {
        for (String[] credentials : new String[][] {{"Sunfire", "wrong-password"}, {"Nobody", PASSWORD}}) {
            MockHttpSession session = new MockHttpSession();
            MvcResult result = logIn(credentials[0], credentials[1], session);
            assertThat(result.getResponse().getRedirectedUrl()).as(credentials[0]).isEqualTo("/login?error");
            assertThat(loggedInAs(session)).isNull();
        }

        navigate("login?error", LoginView.class);
        LoginForm login = $(LoginForm.class).single();
        assertThat(login.isError()).isTrue();
        assertThat(i18n(login, "errorMessage", "title")).isEqualTo("Incorrect username or password");
        assertThat(i18n(login, "errorMessage", "message"))
                .isEqualTo("Check that you have entered the correct username and password and try again.");
    }

    @Test
    void af2_emailNotConfirmed_offersNewConfirmationLink() throws Exception {
        users.save(account("Newbie", "newbie@example.org", Role.USER, false, false));
        MockHttpSession session = new MockHttpSession();
        MvcResult result = logIn("Newbie", PASSWORD, session);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/login?disabled");
        assertThat(session.getAttribute(LoginFailureHandler.DISABLED_USERNAME)).isEqualTo("Newbie");

        showDisabledLoginFor("Newbie");
        assertThat(i18n($(LoginForm.class).single(), "errorMessage", "title")).isEqualTo("Email not confirmed");
        test($(Button.class).withText("Send a new confirmation link").single()).click();

        assertThat(paragraphContaining("We have sent a new link. Please check your inbox.")).isTrue();
        assertThat(mailer.sent()).singleElement().extracting(RecordingMailer.Mail::to).isEqualTo("newbie@example.org");
    }

    @Test
    void af3_accountDisabledByAdmin_notActive() throws Exception {
        users.save(account("Benched", "benched@example.org", Role.USER, false, true));
        MvcResult result = logIn("Benched", PASSWORD, new MockHttpSession());
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/login?disabled");

        showDisabledLoginFor("Benched");
        LoginForm login = $(LoginForm.class).single();
        assertThat(i18n(login, "errorMessage", "title")).isEqualTo("Account not active");
        assertThat(i18n(login, "errorMessage", "message")).isEqualTo("Your account is not active. Contact the administrator.");
        assertThat($(Button.class).withText("Send a new confirmation link").exists()).isFalse();
    }

    @Test
    void af4_forgotPassword_leadsToPasswordReset() {
        navigate(LoginView.class);

        test($(LoginForm.class).single()).forgotPassword();

        assertThat(getCurrentView()).isInstanceOf(ForgotPasswordView.class);
    }

    @Test
    void af5_createAccount_onlyWhileRegistrationIsOpen() {
        navigate(LoginView.class);
        assertThat($(RouterLink.class).withText("Create account").exists()).as("closed").isFalse();

        setRegistrationOpen(true);
        navigate(LoginView.class);
        test($(RouterLink.class).withText("Create account").single()).click();

        assertThat(getCurrentView()).isInstanceOf(RegisterView.class);
    }

    @Test
    @WithMockUser(username = "Sunfire", roles = "USER")
    void af6_alreadyLoggedIn_forwardedToStartPage() {
        navigate("login", StartView.class);

        assertThat(getCurrentView()).isInstanceOf(StartView.class);
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_usernameAndPasswordMandatory() throws Exception {
        for (String[] credentials : new String[][] {{"", PASSWORD}, {"Sunfire", ""}}) {
            MockHttpSession session = new MockHttpSession();
            MvcResult result = logIn(credentials[0], credentials[1], session);
            assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/login?error");
            assertThat(loggedInAs(session)).isNull();
        }
    }

    @Test
    void br02_passwordsStoredAsBcryptHashAndNeverLogged(CapturedOutput output) throws Exception {
        String hash = users.findByUsernameKey("sunfire").orElseThrow().getPasswordHash();
        assertThat(hash).startsWith("{bcrypt}").doesNotContain(PASSWORD);

        logIn("Sunfire", PASSWORD, new MockHttpSession());
        logIn("Sunfire", "wrong-password-123", new MockHttpSession());

        assertThat(output).doesNotContain(PASSWORD).doesNotContain("wrong-password-123");
    }

    @Test
    void br03_sessionLivesWhileATabIsOpenAndEndsAfterTheTimeout() {
        navigate(LoginView.class);
        var configuration = VaadinSession.getCurrent().getConfiguration();

        assertThat(sessionTimeout).as("default idle timeout").isEqualTo(Duration.ofMinutes(30));
        // Open tabs send heartbeats that count as activity, so they keep the session alive.
        assertThat(configuration.isCloseIdleSessions()).isFalse();
        assertThat(Duration.ofSeconds(configuration.getHeartbeatInterval())).isLessThan(sessionTimeout);
    }

    @Test
    void br04_usernameIgnoresCase() throws Exception {
        for (String username : new String[] {"sunfire", "SUNFIRE", "SunFire"}) {
            MockHttpSession session = new MockHttpSession();
            logIn(username, PASSWORD, session);
            assertThat(loggedInAs(session)).as(username).isEqualTo("Sunfire");
        }
    }

    @Test
    void br05_accountStateRevealedOnlyAfterTheCorrectPassword() throws Exception {
        users.save(account("Newbie", "newbie@example.org", Role.USER, false, false));
        users.save(account("Benched", "benched@example.org", Role.USER, false, true));

        for (String username : new String[] {"Newbie", "Benched", "Nobody"}) {
            MockHttpSession session = new MockHttpSession();
            MvcResult result = logIn(username, "wrong-password-123", session);
            assertThat(result.getResponse().getRedirectedUrl()).as(username).isEqualTo("/login?error");
            assertThat(session.getAttribute(LoginFailureHandler.DISABLED_USERNAME)).as(username).isNull();
        }
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void br06_unconfirmedOrDisabledDecidedByEmailConfirmation() throws Exception {
        // Both disabled, both without any confirmation link: only the confirmation time differs.
        users.save(account("Newbie", "newbie@example.org", Role.USER, false, false));
        users.save(account("Benched", "benched@example.org", Role.ADMIN, false, true));

        showDisabledLoginFor("Newbie");
        assertThat(i18n($(LoginForm.class).single(), "errorMessage", "title")).isEqualTo("Email not confirmed");
        showDisabledLoginFor("Benched");
        assertThat(i18n($(LoginForm.class).single(), "errorMessage", "title")).isEqualTo("Account not active");

        for (String username : new String[] {"Newbie", "Benched"}) {
            MockHttpSession session = new MockHttpSession();
            logIn(username, PASSWORD, session);
            assertThat(loggedInAs(session)).as(username).isNull();
        }
    }

    @Test
    void br07_roleBecomesAccess() throws Exception {
        users.save(account("Boss", "boss@example.org", Role.ADMIN, true, true));

        // Spring Security also adds a factor authority (FACTOR_PASSWORD); only the roles matter here.
        assertThat(roles("Boss")).containsExactly("ROLE_ADMIN");
        assertThat(roles("Sunfire")).containsExactly("ROLE_USER");
    }

    @Test
    @WithMockUser(username = "Sunfire", roles = "USER")
    void br07_playersCannotOpenAdminPages() {
        navigate(StartView.class);

        UI.getCurrent().navigate("admin/settings");

        assertThat(getCurrentView()).isNotInstanceOf(AdminSettingsView.class);
        assertThat($(Button.class).withText("Settings").exists()).isFalse();
    }

    @Test
    void br08_sessionIdChangesAtLogin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String before = session.getId();

        logIn("Sunfire", PASSWORD, session);

        assertThat(loggedInAs(session)).isEqualTo("Sunfire");
        assertThat(session.getId()).isNotEqualTo(before);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private AppUser account(String username, String email, Role role, boolean enabled, boolean confirmed) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(role);
        user.setEnabled(enabled);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(confirmed ? Instant.now() : null);
        return user;
    }

    private void setRegistrationOpen(boolean open) {
        AppSetting setting = settings.findById(AppSetting.REGISTRATION_OPEN)
                .orElseGet(() -> new AppSetting(AppSetting.REGISTRATION_OPEN, "false"));
        setting.update(Boolean.toString(open), null, Instant.now());
        settings.save(setting);
    }

    /** The login page as Spring Security shows it after a correct password for a disabled account. */
    private void showDisabledLoginFor(String username) {
        VaadinSession.getCurrent().getSession().setAttribute(LoginFailureHandler.DISABLED_USERNAME, username);
        navigate("login?disabled", LoginView.class);
        assertThat($(LoginForm.class).single().isError()).isTrue();
    }

    private boolean paragraphContaining(String text) {
        return $(Paragraph.class).withCondition(p -> p.isVisible() && p.getElement().getTextRecursively().contains(text))
                .exists();
    }

    /** A text of the login form's i18n, as sent to the browser. */
    private static String i18n(LoginForm login, String group, String key) throws Exception {
        Object i18n = login.getElement().getPropertyRaw("i18n");
        assertThat(i18n).as("i18n property").isNotNull();
        return new org.json.JSONObject(i18n.toString()).getJSONObject(group).getString(key);
    }

    /** A form login as a browser sends it: with the session's cookie. */
    private MvcResult logIn(String username, String password, MockHttpSession session) throws Exception {
        return mvc().perform(post("/login").param("username", username).param("password", password)
                .with(csrf()).session(session)
                .with(request -> {
                    request.setRequestedSessionId(session.getId());
                    request.setRequestedSessionIdValid(true);
                    return request;
                })).andReturn();
    }

    private static String loggedInAs(MockHttpSession session) {
        Object securityContext = session.getAttribute("SPRING_SECURITY_CONTEXT");
        return securityContext == null ? null : ((SecurityContext) securityContext).getAuthentication().getName();
    }

    private java.util.List<String> roles(String username) throws Exception {
        MockHttpSession session = new MockHttpSession();
        logIn(username, PASSWORD, session);
        return ((SecurityContext) session.getAttribute("SPRING_SECURITY_CONTEXT")).getAuthentication()
                .getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_")).toList();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
