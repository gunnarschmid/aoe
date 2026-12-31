package com.nassoman.aoe.usecases.uc028_visitor_register_account;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.mail.Mailer;
import com.nassoman.aoe.model.settings.AppSetting;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailConfirmation;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.registration.ConfirmEmailView;
import com.nassoman.aoe.registration.PendingRegistration;
import com.nassoman.aoe.registration.RegisterView;
import com.nassoman.aoe.registration.RegistrationForm;
import com.nassoman.aoe.registration.RegistrationResult;
import com.nassoman.aoe.registration.RegistrationSentView;
import com.nassoman.aoe.registration.RegistrationService;
import com.nassoman.aoe.registration.ResendResult;
import com.nassoman.aoe.repository.settings.AppSettingRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.security.LoginFailureHandler;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.settings.AdminSettingsView;
import com.nassoman.aoe.settings.ApplicationSettingsService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Switch;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.VaadinSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * UC-028: Visitor Registers a Player Account
 * (spec/use-cases/use-case-028-visitor-register-account.md).
 */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@WithAnonymousUser
class UC028VisitorRegisterAccount extends SpringBrowserlessTest {

    private static final String PASSWORD = "correct-horse-battery";
    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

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
    @Autowired EmailConfirmationRepository links;
    @Autowired AppSettingRepository settingsRepository;
    @Autowired ApplicationSettingsService settings;
    @Autowired RegistrationService registration;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired WebApplicationContext context;

    @BeforeEach
    void setUp() {
        links.deleteAll();
        users.deleteAll();
        mailer.reset();
        setRegistrationOpen(true);
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_signUpConfirmEmailAndLogIn() throws Exception {
        // Steps 1–3
        navigate(StartView.class);
        test($(Button.class).withText("Create account").single()).click();
        assertThat(getCurrentView()).isInstanceOf(RegisterView.class);
        fillIn("Gunnar", "Gunnar@Example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();

        // Steps 4–5: disabled USER account with a password hash
        AppUser account = users.findByUsernameKey("gunnar").orElseThrow();
        assertThat(account.getRole()).isEqualTo(Role.USER);
        assertThat(account.isEnabled()).isFalse();
        assertThat(account.getEmail()).isEqualTo("gunnar@example.org");
        assertThat(passwordEncoder.matches(PASSWORD, account.getPasswordHash())).isTrue();

        // Step 6: the link is emailed
        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("gunnar@example.org");
            assertThat(mail.subject()).isEqualTo("Confirm your Ashes of Empire account");
            assertThat(mail.body()).contains("http://localhost:8080/register/confirm?token=")
                    .contains("valid for 24 hours");
        });

        // Step 7: "Check your inbox" names the address
        assertThat(getCurrentView()).isInstanceOf(RegistrationSentView.class);
        assertThat(heading()).isEqualTo("Check your inbox");
        assertThat(paragraphContaining("gunnar@example.org")).isTrue();

        // Steps 8–10
        navigate("register/confirm?token=" + tokenFrom(mailer.last()), ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Account confirmed");
        assertThat(users.findByUsernameKey("gunnar").orElseThrow().isEnabled()).isTrue();
        assertThat(links.findAll()).singleElement().extracting(EmailConfirmation::getUsedAt).isNotNull();
        test($(Button.class).withText("Go to login").single()).click();
        assertThat(getCurrentView()).isInstanceOf(LoginView.class);

        // Postcondition: the visitor can log in (UC-001)
        assertThat(logIn("Gunnar", PASSWORD)).isEqualTo("Gunnar");
    }

    @Test
    void mainFlow_signUpReachableFromLoginPage() {
        navigate(LoginView.class);
        RouterLink link = $(RouterLink.class).withText("Create account").single();
        assertThat(link.isVisible()).isTrue();
        test(link).click();
        assertThat(getCurrentView()).isInstanceOf(RegisterView.class);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_registrationClosed_noFormAndNoLinks() {
        setRegistrationOpen(false);

        navigate(RegisterView.class);
        assertThat(paragraphContaining("Registration is currently closed.")).isTrue();
        assertThat($(TextField.class).exists()).isFalse();

        navigate(StartView.class);
        assertThat($(Button.class).withText("Create account").exists()).isFalse();
        assertThat($(Button.class).withText("Log in").exists()).isTrue();

        navigate(LoginView.class);
        assertThat($(RouterLink.class).withText("Create account").exists()).isFalse();

        assertThat(registration.register(form("Gunnar", "g@example.org", PASSWORD)))
                .isInstanceOf(RegistrationResult.Closed.class);
        assertThat(users.count()).isZero();
    }

    @Test
    void af1_closedWhileFormIsOpen_submitShowsClosed() {
        navigate(RegisterView.class);
        fillIn("Gunnar", "g@example.org", PASSWORD, PASSWORD);
        setRegistrationOpen(false);

        test($(Button.class).withText("Create account").single()).click();

        assertThat(paragraphContaining("Registration is currently closed.")).isTrue();
        assertThat(users.count()).isZero();
    }

    @Test
    @WithMockUser(username = "Gunnar", roles = "USER")
    void af2_alreadyLoggedIn_redirectedAway() {
        navigate("register", StartView.class);
        assertThat(paragraphContaining("You are logged in as Gunnar.")).isTrue();
    }

    @Test
    void af3_invalidInput_errorsAtFieldsAndPasswordsCleared() {
        navigate(RegisterView.class);
        fillIn("x", "not-an-email", "short", "other");
        test($(Button.class).withText("Create account").single()).click();

        assertThat(getCurrentView()).isInstanceOf(RegisterView.class);
        TextField username = $(TextField.class).withLabel("Username").single();
        EmailField email = $(EmailField.class).single();
        PasswordField password = $(PasswordField.class).withLabel("Password").single();
        PasswordField repeated = $(PasswordField.class).withLabel("Repeat password").single();
        assertThat(username.isInvalid()).isTrue();
        assertThat(username.getErrorMessage()).startsWith("Username must be 3–20 characters");
        assertThat(email.isInvalid()).isTrue();
        assertThat(email.getErrorMessage()).isEqualTo("This is not a valid email address.");
        assertThat(password.getErrorMessage()).isEqualTo("Password must be at least 10 characters long.");
        assertThat(repeated.getErrorMessage()).isEqualTo("The passwords do not match.");
        // Password fields are cleared; the others keep their values.
        assertThat(password.getValue()).isEmpty();
        assertThat(repeated.getValue()).isEmpty();
        assertThat(username.getValue()).isEqualTo("x");
        assertThat(email.getValue()).isEqualTo("not-an-email");
        assertThat(users.count()).isZero();
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af3_emptyForm_everyFieldReported() {
        navigate(RegisterView.class);
        test($(Button.class).withText("Create account").single()).click();

        assertThat($(TextField.class).withLabel("Username").single().getErrorMessage()).isEqualTo("Enter a username.");
        assertThat($(EmailField.class).single().getErrorMessage()).isEqualTo("Enter your email address.");
        assertThat($(PasswordField.class).withLabel("Password").single().getErrorMessage()).isEqualTo("Enter a password.");
        assertThat($(PasswordField.class).withLabel("Repeat password").single().getErrorMessage())
                .isEqualTo("Repeat the password.");
    }

    @Test
    void af3_correctedInput_errorsDisappear() {
        navigate(RegisterView.class);
        fillIn("x", "g@example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();
        assertThat($(TextField.class).withLabel("Username").single().isInvalid()).isTrue();

        fillIn("Gunnar", "g@example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();

        assertThat(getCurrentView()).isInstanceOf(RegistrationSentView.class);
    }

    @Test
    void af4_usernameTaken_regardlessOfCase() {
        users.save(account("Gunnar", "first@example.org", Role.USER, false));

        navigate(RegisterView.class);
        fillIn("GUNNAR", "second@example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();

        TextField username = $(TextField.class).withLabel("Username").single();
        assertThat(username.isInvalid()).isTrue();
        assertThat(username.getErrorMessage()).isEqualTo("This username is already taken.");
        assertThat(users.count()).isEqualTo(1);
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af5_emailInUse_looksLikeSuccessAndOwnerIsWarned() {
        AppUser owner = users.save(account("owner", "gunnar@example.org", Role.USER, true));

        navigate(RegisterView.class);
        fillIn("Someone", " Gunnar@EXAMPLE.org ", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();

        assertThat(getCurrentView()).isInstanceOf(RegistrationSentView.class);
        assertThat(heading()).isEqualTo("Check your inbox");
        assertThat(paragraphContaining("gunnar@example.org")).isTrue();
        assertThat(users.findAll()).singleElement().extracting(AppUser::getId).isEqualTo(owner.getId());
        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("gunnar@example.org");
            assertThat(mail.subject()).isEqualTo("Sign-up attempt with your email address");
            assertThat(mail.body()).contains("Someone tried to create an Ashes of Empire account with your email address");
            assertThat(mail.body()).doesNotContain("token=");
        });

        // "Send again" answers as usual but sends nothing.
        test($(Button.class).withText("Send again").single()).click();
        assertThat(paragraphContaining("We have sent a new link.")).isTrue();
        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void af6_mailFails_accountKeptAndSendAgainOffered() {
        mailer.setFailing(true);

        navigate(RegisterView.class);
        fillIn("Gunnar", "gunnar@example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();

        assertThat(getCurrentView()).isInstanceOf(RegistrationSentView.class);
        assertThat(heading()).isEqualTo("Email not sent");
        assertThat(paragraphContaining("We could not send the confirmation email. Please try again later.")).isTrue();
        AppUser account = users.findByUsernameKey("gunnar").orElseThrow();
        assertThat(account.isEnabled()).isFalse();
        assertThat(links.count()).isEqualTo(1);

        // Later the server works again.
        mailer.setFailing(false);
        agePendingLinks(Duration.ofMinutes(2));
        test($(Button.class).withText("Send again").single()).click();

        assertThat(paragraphContaining("We have sent a new link.")).isTrue();
        assertThat(heading()).isEqualTo("Check your inbox");
        assertThat(mailer.sent()).singleElement().extracting(RecordingMailer.Mail::to).isEqualTo("gunnar@example.org");
    }

    @Test
    void af6_resendStillFailing_messageShown() {
        mailer.setFailing(true);
        signUp("Gunnar", "gunnar@example.org");
        agePendingLinks(Duration.ofMinutes(2));

        test($(Button.class).withText("Send again").single()).click();

        assertThat(paragraphContaining("We could not send the email. Please try again later.")).isTrue();
    }

    @Test
    void af7_sendAgain_newLinkAndOldOneInvalid() {
        signUp("Gunnar", "gunnar@example.org");
        String oldToken = tokenFrom(mailer.last());
        agePendingLinks(Duration.ofMinutes(2));

        test($(Button.class).withText("Send again").single()).click();

        assertThat(paragraphContaining("We have sent a new link.")).isTrue();
        assertThat(mailer.sent()).hasSize(2);
        String newToken = tokenFrom(mailer.last());
        assertThat(newToken).isNotEqualTo(oldToken);

        navigate("register/confirm?token=" + oldToken, ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Link not valid");

        navigate("register/confirm?token=" + newToken, ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Account confirmed");
    }

    @Test
    void af7_sendAgainTooSoon_rateLimited() {
        signUp("Gunnar", "gunnar@example.org");

        test($(Button.class).withText("Send again").single()).click();

        assertThat(paragraphContaining("Please wait before requesting another email.")).isTrue();
        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void af8_linkExpired_sendNewLink() {
        signUp("Gunnar", "gunnar@example.org");
        String token = tokenFrom(mailer.last());
        links.findAll().forEach(link -> {
            link.setCreatedAt(Instant.now().minus(Duration.ofHours(25)));
            link.setExpiresAt(Instant.now().minus(Duration.ofHours(1)));
            links.save(link);
        });

        navigate("register/confirm?token=" + token, ConfirmEmailView.class);

        assertThat(heading()).isEqualTo("Link expired");
        assertThat(paragraphContaining("This link has expired.")).isTrue();
        assertThat(users.findByUsernameKey("gunnar").orElseThrow().isEnabled()).isFalse();

        test($(Button.class).withText("Send a new link").single()).click();
        assertThat(paragraphContaining("We have sent a new link. Please check your inbox.")).isTrue();
        assertThat($(Button.class).withText("Send a new link").exists()).isFalse();
        assertThat(mailer.sent()).hasSize(2);

        navigate("register/confirm?token=" + tokenFrom(mailer.last()), ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Account confirmed");
    }

    @Test
    void af9_unknownLink_notValid() {
        navigate("register/confirm?token=unknown-token", ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Link not valid");
        assertThat(paragraphContaining("This link is not valid.")).isTrue();
        test($(RouterLink.class).withText("Create an account").single()).click();
        assertThat(getCurrentView()).isInstanceOf(RegisterView.class);

        navigate("register/confirm", ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Link not valid");
    }

    @Test
    void af9_linkUsedAgain_alreadyConfirmed() {
        signUp("Gunnar", "gunnar@example.org");
        String token = tokenFrom(mailer.last());
        navigate("register/confirm?token=" + token, ConfirmEmailView.class);

        navigate("register/confirm?token=" + token, ConfirmEmailView.class);

        assertThat(heading()).isEqualTo("Already confirmed");
        assertThat(paragraphContaining("Your account is already confirmed.")).isTrue();
        test($(Button.class).withText("Go to login").single()).click();
        assertThat(getCurrentView()).isInstanceOf(LoginView.class);
    }

    @Test
    @WithMockUser(username = "boss", roles = "ADMIN")
    void af10_adminSwitchesRegistrationOff() {
        AppUser admin = users.save(account("boss", "boss@example.org", Role.ADMIN, true));

        navigate(AdminSettingsView.class);
        Switch registrationOpen = $(Switch.class).withLabel("Registration open").single();
        assertThat(registrationOpen.getValue()).isTrue();
        assertThat($(Button.class).withText("Save").exists()).as("no separate save step to forget").isFalse();
        registrationOpen.setValue(false);

        assertThat(test($(Notification.class).single()).getText()).isEqualTo(Texts.t(AdminSettingsView.SAVED_CLOSED));
        assertThat(settings.isRegistrationOpen()).isFalse();
        AppSetting setting = settingsRepository.findById(AppSetting.REGISTRATION_OPEN).orElseThrow();
        assertThat(setting.getUpdatedAt()).isNotNull();
        assertThat(setting.getUpdatedBy().getId()).isEqualTo(admin.getId());

        // Applies immediately.
        assertThat(registration.register(form("Gunnar", "g@example.org", PASSWORD)))
                .isInstanceOf(RegistrationResult.Closed.class);
    }

    @Test
    @WithMockUser(username = "boss", roles = "ADMIN")
    void af10_adminSwitchesRegistrationOn() {
        users.save(account("boss", "boss@example.org", Role.ADMIN, true));
        setRegistrationOpen(false);

        navigate(AdminSettingsView.class);
        $(Switch.class).withLabel("Registration open").single().setValue(true);

        assertThat(settings.isRegistrationOpen()).isTrue();
        assertThat(test($(Notification.class).single()).getText()).isEqualTo(Texts.t(AdminSettingsView.SAVED_OPEN));
    }

    @Test
    @WithMockUser(username = "boss", roles = "ADMIN")
    void af10_startPageLeadsAdminToSettings() {
        navigate(StartView.class);
        test($(Button.class).withText("Settings").single()).click();
        assertThat(getCurrentView()).isInstanceOf(AdminSettingsView.class);
    }

    @Test
    void af10_settingsNotReachableWithoutLogin() {
        navigate("admin/settings", LoginView.class);
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_usernameRules() {
        assertUsernameRejected("ab");
        assertUsernameRejected("a".repeat(21));
        assertUsernameRejected("Gun nar");
        assertUsernameRejected("Gunnär");
        assertThat(registration.register(form("a-_", "a@example.org", PASSWORD)))
                .isInstanceOf(RegistrationResult.Submitted.class);
        assertThat(registration.register(form("B".repeat(20), "b@example.org", PASSWORD)))
                .isInstanceOf(RegistrationResult.Submitted.class);
        // Unique regardless of case (see AF-4); the spelling is kept.
        assertThat(registration.register(form("A-_", "c@example.org", PASSWORD)))
                .isInstanceOf(RegistrationResult.Invalid.class);
        assertThat(users.findByUsernameKey("a-_").orElseThrow().getUsername()).isEqualTo("a-_");
    }

    @Test
    void br01_usernameNeverShownToOtherPlayers() {
        // No page of this use case lists accounts; the only place the username appears is the
        // logged-in user's own start page.
        navigate(StartView.class);
        assertThat(paragraphContaining("logged in")).isFalse();
    }

    @Test
    void br02_emailTrimmedAndUniqueRegardlessOfCase() {
        registration.register(form("Gunnar", "  Gunnar@Example.ORG ", PASSWORD));
        assertThat(users.findByUsernameKey("gunnar").orElseThrow().getEmail()).isEqualTo("gunnar@example.org");

        var second = registration.register(form("Other", "GUNNAR@example.org", PASSWORD));
        assertThat(second).isInstanceOf(RegistrationResult.Submitted.class);
        assertThat(((RegistrationResult.Submitted) second).pending().userId()).isNull();
        assertThat(users.count()).isEqualTo(1);

        assertThat(registration.register(form("Third", "third@@example.org", PASSWORD)))
                .isInstanceOf(RegistrationResult.Invalid.class);
    }

    @Test
    void br03_passwordAtLeastTenCharactersStoredAsHashOnly(CapturedOutput output) {
        assertThat(registration.register(form("Gunnar", "g@example.org", "123456789")))
                .isInstanceOf(RegistrationResult.Invalid.class);
        assertThat(registration.register(form("Gunnar", "g@example.org", "1234567890")))
                .isInstanceOf(RegistrationResult.Submitted.class);

        AppUser account = users.findByUsernameKey("gunnar").orElseThrow();
        assertThat(account.getPasswordHash()).startsWith("{bcrypt}$2").doesNotContain("1234567890");
        assertThat(output).doesNotContain("1234567890");
    }

    @Test
    void br04_passwordsMustMatch() {
        var result = registration.register(new RegistrationForm("Gunnar", "g@example.org", PASSWORD, PASSWORD + "x"));
        assertThat(result).isInstanceOfSatisfying(RegistrationResult.Invalid.class, invalid ->
                assertThat(invalid.errors()).containsOnlyKeys(RegistrationResult.Field.REPEATED_PASSWORD));
        assertThat(users.count()).isZero();
    }

    @Test
    void br05_newAccountsAreAlwaysPlayers() {
        registration.register(form("admin2", "a@example.org", PASSWORD));
        assertThat(users.findByUsernameKey("admin2").orElseThrow().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void br06_unconfirmedAccountCannotLogIn_loginPageOffersNewLink() throws Exception {
        signUp("Gunnar", "gunnar@example.org");
        agePendingLinks(Duration.ofMinutes(2));

        MockHttpSession session = new MockHttpSession();
        mvc().perform(post("/login").param("username", "Gunnar").param("password", PASSWORD).with(csrf()).session(session))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?disabled"));
        assertThat(session.getAttribute(LoginFailureHandler.DISABLED_USERNAME)).isEqualTo("Gunnar");

        VaadinSession.getCurrent().getSession().setAttribute(LoginFailureHandler.DISABLED_USERNAME, "Gunnar");
        navigate("login?disabled", LoginView.class);
        LoginForm login = $(LoginForm.class).single();
        assertThat(login.isError()).isTrue();
        assertThat(errorTitle(login)).isEqualTo("Email not confirmed");

        test($(Button.class).withText("Send a new confirmation link").single()).click();
        assertThat(paragraphContaining("We have sent a new link. Please check your inbox.")).isTrue();
        assertThat(mailer.sent()).hasSize(2);
        assertThat(mailer.last().to()).isEqualTo("gunnar@example.org");
    }

    @Test
    void br06_confirmedThenDisabledAccount_notActiveMessage() throws Exception {
        signUp("Gunnar", "gunnar@example.org");
        navigate("register/confirm?token=" + tokenFrom(mailer.last()), ConfirmEmailView.class);
        AppUser account = users.findByUsernameKey("gunnar").orElseThrow();
        account.setEnabled(false);
        users.save(account);

        mvc().perform(formLogin().user("Gunnar").password(PASSWORD)).andExpect(redirectedUrl("/login?disabled"));
        VaadinSession.getCurrent().getSession().setAttribute(LoginFailureHandler.DISABLED_USERNAME, "Gunnar");
        navigate("login?disabled", LoginView.class);

        assertThat(errorTitle($(LoginForm.class).single())).isEqualTo("Account not active");
        assertThat($(Button.class).withText("Send a new confirmation link").exists()).isFalse();
    }

    @Test
    void br06_wrongPassword_ordinaryError() throws Exception {
        signUp("Gunnar", "gunnar@example.org");
        navigate("register/confirm?token=" + tokenFrom(mailer.last()), ConfirmEmailView.class);

        mvc().perform(formLogin().user("Gunnar").password("wrong-password")).andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void br07_linkValid24HoursSingleUseNewestOnlyAndOnlyHashStored() throws Exception {
        signUp("Gunnar", "gunnar@example.org");
        String token = tokenFrom(mailer.last());

        EmailConfirmation link = links.findAll().getFirst();
        assertThat(Duration.between(link.getCreatedAt(), link.getExpiresAt())).isEqualTo(Duration.ofHours(24));
        // 256 random bits, URL-safe Base64 without padding.
        assertThat(token).hasSize(43);
        assertThat(link.getTokenHash()).isEqualTo(sha256(token)).isNotEqualTo(token);

        // Newest only: a second link invalidates the first.
        agePendingLinks(Duration.ofMinutes(2));
        assertThat(registration.resend(pendingOf("gunnar"))).isEqualTo(ResendResult.SENT);
        assertThat(links.findAll()).filteredOn(l -> l.getInvalidatedAt() != null).hasSize(1);

        // Single use.
        String newest = tokenFrom(mailer.last());
        navigate("register/confirm?token=" + newest, ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Account confirmed");
        navigate("register/confirm?token=" + newest, ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Already confirmed");
    }

    @Test
    void br08_registeredEmailCannotBeTold() {
        users.save(account("owner", "taken@example.org", Role.USER, true));

        navigate(RegisterView.class);
        fillIn("Fresh", "fresh@example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();
        String freshPage = pageText().replace("fresh@example.org", "<email>");

        navigate(RegisterView.class);
        fillIn("Other", "taken@example.org", PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();
        String takenPage = pageText().replace("taken@example.org", "<email>");

        assertThat(takenPage).isEqualTo(freshPage);
    }

    @Test
    void br09_sendAgainOncePerMinuteAndFiveTimesPerDay() {
        signUp("Gunnar", "gunnar@example.org");
        PendingRegistration pending = pendingOf("gunnar");

        assertThat(registration.resend(pending)).isEqualTo(ResendResult.RATE_LIMITED);
        for (int i = 1; i <= 5; i++) {
            agePendingLinks(Duration.ofMinutes(2));
            assertThat(registration.resend(pending)).as("resend %d", i).isEqualTo(ResendResult.SENT);
        }
        agePendingLinks(Duration.ofMinutes(2));
        assertThat(registration.resend(pending)).as("sixth resend within a day").isEqualTo(ResendResult.RATE_LIMITED);
        assertThat(mailer.sent()).hasSize(6);

        // A day later it works again.
        agePendingLinks(Duration.ofHours(24));
        assertThat(registration.resend(pending)).isEqualTo(ResendResult.SENT);
    }

    @Test
    void br10_unconfirmedAccountsDeletedAfterSevenDays() {
        signUp("Old", "old@example.org");
        signUp("Young", "young@example.org");
        signUp("Confirmed", "confirmed@example.org");
        navigate("register/confirm?token=" + tokenFrom(mailer.last()), ConfirmEmailView.class);
        AppUser confirmedThenDisabled = users.findByUsernameKey("confirmed").orElseThrow();
        confirmedThenDisabled.setEnabled(false);
        users.save(confirmedThenDisabled);
        AppUser enabledAdmin = users.save(account("boss", "boss@example.org", Role.ADMIN, true));
        for (String name : new String[] {"old", "confirmed"}) {
            AppUser user = users.findByUsernameKey(name).orElseThrow();
            user.setCreatedAt(Instant.now().minus(Duration.ofDays(8)));
            users.save(user);
        }
        enabledAdmin.setCreatedAt(Instant.now().minus(Duration.ofDays(30)));
        users.save(enabledAdmin);

        assertThat(registration.deleteUnconfirmedAccounts()).isEqualTo(1);

        assertThat(users.findByUsernameKey("old")).isEmpty();
        assertThat(users.findByUsernameKey("young")).isPresent();
        assertThat(users.findByUsernameKey("confirmed")).isPresent();
        assertThat(users.findByUsernameKey("boss")).isPresent();
        assertThat(links.count()).as("links of Young and Confirmed").isEqualTo(2);
        // Username and email are free again.
        assertThat(registration.register(form("Old", "old@example.org", PASSWORD)))
                .isInstanceOfSatisfying(RegistrationResult.Submitted.class,
                        s -> assertThat(s.pending().userId()).isNotNull());
    }

    @Test
    void br11_registrationClosedOnNewInstallation() throws Exception {
        String migration = new ClassPathResource("db/migration/V1__schema.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        assertThat(migration).contains("VALUES ('REGISTRATION_OPEN', 'false')");

        settingsRepository.deleteAll();
        assertThat(settings.isRegistrationOpen()).as("missing setting").isFalse();
    }

    @Test
    void br12_signupWarningAtMostOncePerDayPerAddress() {
        AppUser owner = users.save(account("owner", "owner@example.org", Role.USER, true));

        // Repeated attempts within 24 hours: one warning, and every answer looks like success.
        for (int attempt = 1; attempt <= 3; attempt++) {
            assertThat(registration.register(form("Someone" + attempt, "Owner@Example.org", PASSWORD)))
                    .as("attempt %d", attempt)
                    .isInstanceOfSatisfying(RegistrationResult.Submitted.class,
                            s -> assertThat(s.pending().email()).isEqualTo("owner@example.org"));
        }
        assertThat(mailer.sent()).hasSize(1);
        Instant warnedAt = users.findById(owner.getId()).orElseThrow().getSignupWarningSentAt();
        assertThat(warnedAt).isNotNull();

        // Another address is limited on its own.
        users.save(account("other", "other@example.org", Role.USER, true));
        registration.register(form("Someone4", "other@example.org", PASSWORD));
        assertThat(mailer.sent()).hasSize(2);

        // After 24 hours the owner is warned again.
        AppUser aged = users.findById(owner.getId()).orElseThrow();
        aged.setSignupWarningSentAt(warnedAt.minus(RegistrationService.SIGNUP_WARNING_INTERVAL).minusSeconds(1));
        users.save(aged);
        registration.register(form("Someone5", "owner@example.org", PASSWORD));
        assertThat(mailer.sent()).hasSize(3);
        assertThat(mailer.sent().getLast().to()).isEqualTo("owner@example.org");
        assertThat(users.count()).as("no account created").isEqualTo(2);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void setRegistrationOpen(boolean open) {
        AppSetting setting = settingsRepository.findById(AppSetting.REGISTRATION_OPEN)
                .orElseGet(() -> new AppSetting(AppSetting.REGISTRATION_OPEN, "false"));
        setting.update(Boolean.toString(open), null, Instant.now());
        settingsRepository.save(setting);
    }

    private void fillIn(String username, String email, String password, String repeated) {
        test($(TextField.class).withLabel("Username").single()).setValue(username);
        test($(EmailField.class).single()).setValue(email);
        test($(PasswordField.class).withLabel("Password").single()).setValue(password);
        test($(PasswordField.class).withLabel("Repeat password").single()).setValue(repeated);
    }

    private void signUp(String username, String email) {
        navigate(RegisterView.class);
        fillIn(username, email, PASSWORD, PASSWORD);
        test($(Button.class).withText("Create account").single()).click();
        assertThat(getCurrentView()).isInstanceOf(RegistrationSentView.class);
    }

    private PendingRegistration pendingOf(String usernameKey) {
        AppUser user = users.findByUsernameKey(usernameKey).orElseThrow();
        return new PendingRegistration(user.getId(), user.getEmail(), true);
    }

    /** Moves all links into the past, as if time had passed since they were sent. */
    private void agePendingLinks(Duration by) {
        links.findAll().forEach(link -> {
            link.setCreatedAt(link.getCreatedAt().minus(by));
            links.save(link);
        });
    }

    private void assertUsernameRejected(String username) {
        assertThat(registration.register(form(username, "x@example.org", PASSWORD)))
                .as(username).isInstanceOfSatisfying(RegistrationResult.Invalid.class, invalid ->
                        assertThat(invalid.errors()).containsKey(RegistrationResult.Field.USERNAME));
    }

    private static RegistrationForm form(String username, String email, String password) {
        return new RegistrationForm(username, email, password, password);
    }

    private AppUser account(String username, String email, Role role, boolean enabled) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(role);
        user.setEnabled(enabled);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setCreatedAt(Instant.now());
        return user;
    }

    /** The error title the login form shows, as sent to the browser. */
    private static String errorTitle(LoginForm login) throws Exception {
        Object i18n = login.getElement().getPropertyRaw("i18n");
        assertThat(i18n).as("i18n property").isNotNull();
        return new org.json.JSONObject(i18n.toString()).getJSONObject("errorMessage").getString("title");
    }

    private String heading() {
        return $(H1.class).single().getText();
    }

    private boolean paragraphContaining(String text) {
        return $(Paragraph.class).withCondition(p -> p.isVisible() && p.getElement().getTextRecursively().contains(text))
                .exists();
    }

    private String pageText() {
        return getCurrentView().getElement().getTextRecursively();
    }

    private static String tokenFrom(RecordingMailer.Mail mail) {
        Matcher matcher = TOKEN.matcher(mail.body());
        assertThat(matcher.find()).as("link in email").isTrue();
        return matcher.group(1);
    }

    private static String sha256(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * Logs in through Spring Security's form login and returns the name of the user in the
     * resulting session, or null if the login failed.
     */
    private String logIn(String username, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc().perform(post("/login").param("username", username).param("password", password).with(csrf()).session(session));
        Object context = session.getAttribute("SPRING_SECURITY_CONTEXT");
        return context == null ? null
                : ((org.springframework.security.core.context.SecurityContext) context).getAuthentication().getName();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
