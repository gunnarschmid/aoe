package com.nassoman.aoe.usecases.uc030_visitor_reset_password;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailConfirmation;
import com.nassoman.aoe.model.user.PasswordReset;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.passwordreset.ForgotPasswordView;
import com.nassoman.aoe.passwordreset.PasswordResetSentView;
import com.nassoman.aoe.passwordreset.PasswordResetService;
import com.nassoman.aoe.passwordreset.ResetPasswordView;
import com.nassoman.aoe.registration.ConfirmEmailView;
import com.nassoman.aoe.registration.RegistrationService;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.security.ActiveSessions;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.login.LoginForm;
import com.vaadin.flow.component.textfield.PasswordField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.router.RouterLink;
import jakarta.servlet.http.HttpSessionEvent;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * UC-030: Visitor Resets a Forgotten Password
 * (spec/use-cases/use-case-030-visitor-reset-password.md).
 */
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
@WithAnonymousUser
class UC030VisitorResetPassword extends SpringBrowserlessTest {

    private static final String OLD_PASSWORD = "correct-horse-battery";
    private static final String NEW_PASSWORD = "purple-monkey-dishwasher";
    private static final Pattern TOKEN = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)");
    private static final String SENT_AGAIN = "If an account matches, we have sent a new link.";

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
    @Autowired PasswordResetRepository resets;
    @Autowired EmailConfirmationRepository confirmations;
    @Autowired PasswordResetService passwordReset;
    @Autowired RegistrationService registration;
    @Autowired ActiveSessions activeSessions;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired WebApplicationContext context;

    private AppUser player;

    @BeforeEach
    void setUp() {
        resets.deleteAll();
        confirmations.deleteAll();
        users.deleteAll();
        mailer.reset();
        player = users.save(confirmedAccount("Sunfire", "sunfire@example.org", Role.PLAYER));
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_requestLinkSetPasswordAndLogIn() throws Exception {
        // 1. "Forgot password?" on the login page
        navigate(LoginView.class);
        test($(LoginForm.class).single()).forgotPassword();
        assertThat(getCurrentView()).isInstanceOf(ForgotPasswordView.class);

        // 2.–3. Request form
        assertThat(heading()).isEqualTo("Forgot password");
        test($(TextField.class).withLabel("Username or email").single()).setValue("sunfire");
        test($(Button.class).withText("Send reset link").single()).click();

        // 4.–6. Link sent, "Check your inbox"
        assertThat(getCurrentView()).isInstanceOf(PasswordResetSentView.class);
        assertThat(heading()).isEqualTo("Check your inbox");
        assertThat(paragraphContaining("The link is valid for 1 hour.")).isTrue();
        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("sunfire@example.org");
            assertThat(mail.subject()).isEqualTo("Reset your Ashes of Empire password");
            assertThat(mail.body()).contains("http://localhost:8080/reset-password?token=");
        });

        // 7.–8. Open the link
        navigate("reset-password?token=" + tokenFrom(mailer.last()), ResetPasswordView.class);
        assertThat(heading()).isEqualTo("Set a new password");

        // 9.–11. Set the password
        setNewPassword(NEW_PASSWORD, NEW_PASSWORD);
        assertThat(heading()).isEqualTo("Password changed");
        assertThat(paragraphContaining("You can log in now.")).isTrue();
        test($(Button.class).withText("Go to login").single()).click();
        assertThat(getCurrentView()).isInstanceOf(LoginView.class);

        // Postconditions
        assertThat(resets.findAll()).singleElement().extracting(PasswordReset::getUsedAt).isNotNull();
        assertThat(logIn("Sunfire", NEW_PASSWORD)).isEqualTo("Sunfire");
        assertThat(logIn("Sunfire", OLD_PASSWORD)).isNull();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Sunfire", roles = "PLAYER")
    void af1_loggedIn_forwardedToStartPage() {
        navigate("forgot-password", StartView.class);

        assertThat(getCurrentView()).isInstanceOf(StartView.class);
    }

    @Test
    void af2_fieldEmpty_errorAndNothingSent() {
        navigate(ForgotPasswordView.class);
        TextField field = $(TextField.class).withLabel("Username or email").single();
        test(field).setValue("   ");

        test($(Button.class).withText("Send reset link").single()).click();

        assertThat(getCurrentView()).isInstanceOf(ForgotPasswordView.class);
        assertThat(field.isInvalid()).isTrue();
        assertThat(field.getErrorMessage()).isEqualTo("Enter your username or email address.");
        assertThat(mailer.sent()).isEmpty();
        assertThat(resets.count()).isZero();
    }

    @Test
    void af3_noMatchingAccount_samePageNothingSent() {
        requestOnForm("nobody@example.org");

        assertThat(getCurrentView()).isInstanceOf(PasswordResetSentView.class);
        assertThat(heading()).isEqualTo("Check your inbox");
        assertThat(mailer.sent()).isEmpty();
        assertThat(resets.count()).isZero();
    }

    @Test
    void af4_mailFails_samePageAndErrorLogged(CapturedOutput output) {
        mailer.setFailing(true);

        requestOnForm("Sunfire");

        assertThat(getCurrentView()).isInstanceOf(PasswordResetSentView.class);
        assertThat(heading()).isEqualTo("Check your inbox");
        assertThat(resets.count()).as("link kept").isEqualTo(1);
        assertThat(output).contains("Password reset email for account " + player.getId() + " could not be sent");

        // Send again works once the mail server is back.
        mailer.setFailing(false);
        ageLinks(Duration.ofMinutes(2));
        test($(Button.class).withText("Send again").single()).click();
        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void af5_sendAgain_newLinkAndSameAnswerInEveryCase() {
        requestOnForm("Sunfire");
        String oldToken = tokenFrom(mailer.last());
        ageLinks(Duration.ofMinutes(2));

        test($(Button.class).withText("Send again").single()).click();

        assertThat(paragraphContaining(SENT_AGAIN)).isTrue();
        assertThat(mailer.sent()).hasSize(2);
        String newToken = tokenFrom(mailer.last());
        assertThat(newToken).isNotEqualTo(oldToken);
        // Within the minute: nothing sent, same answer.
        test($(Button.class).withText("Send again").single()).click();
        assertThat(paragraphContaining(SENT_AGAIN)).isTrue();
        assertThat(mailer.sent()).hasSize(2);

        navigate("reset-password?token=" + oldToken, ResetPasswordView.class);
        assertThat(heading()).isEqualTo("Link not valid");
        navigate("reset-password?token=" + newToken, ResetPasswordView.class);
        assertThat(heading()).isEqualTo("Set a new password");

        // Unknown input: same answer, nothing sent.
        requestOnForm("nobody");
        test($(Button.class).withText("Send again").single()).click();
        assertThat(paragraphContaining(SENT_AGAIN)).isTrue();
        assertThat(mailer.sent()).hasSize(2);
    }

    @Test
    void af6_linkExpired_sendNewLink() {
        passwordReset.requestReset("Sunfire");
        String token = tokenFrom(mailer.last());
        resets.findAll().forEach(link -> {
            link.setCreatedAt(Instant.now().minus(Duration.ofMinutes(90)));
            link.setExpiresAt(Instant.now().minus(Duration.ofMinutes(30)));
            resets.save(link);
        });

        navigate("reset-password?token=" + token, ResetPasswordView.class);

        assertThat(heading()).isEqualTo("Link expired");
        assertThat(paragraphContaining("This link has expired. Request a new one.")).isTrue();
        test($(Button.class).withText("Send a new link").single()).click();
        assertThat(paragraphContaining(SENT_AGAIN)).isTrue();
        assertThat(mailer.sent()).hasSize(2);

        navigate("reset-password?token=" + tokenFrom(mailer.last()), ResetPasswordView.class);
        assertThat(heading()).isEqualTo("Set a new password");
    }

    @Test
    void af7_linkNotValid_usedReplacedUnknownOrMissing() {
        passwordReset.requestReset("Sunfire");
        String used = tokenFrom(mailer.last());
        assertThat(passwordReset.resetPassword(used, NEW_PASSWORD, NEW_PASSWORD))
                .isInstanceOf(com.nassoman.aoe.passwordreset.PasswordResetResult.Changed.class);

        for (String url : new String[] {"reset-password?token=" + used, "reset-password?token=unknown",
                "reset-password?token=" + used.substring(0, 20), "reset-password"}) {
            navigate(url, ResetPasswordView.class);
            assertThat(heading()).as(url).isEqualTo("Link not valid");
            assertThat(paragraphContaining("It may have been used already or replaced by a newer one.")).isTrue();
        }
        test($(RouterLink.class).withText("Request a new link").single()).click();
        assertThat(getCurrentView()).isInstanceOf(ForgotPasswordView.class);
    }

    @Test
    void af8_passwordInvalid_errorsFieldsClearedLinkStillValid() throws Exception {
        passwordReset.requestReset("Sunfire");
        String token = tokenFrom(mailer.last());
        navigate("reset-password?token=" + token, ResetPasswordView.class);
        PasswordField password = $(PasswordField.class).withLabel("New password").single();
        PasswordField repeated = $(PasswordField.class).withLabel("Repeat password").single();

        setNewPassword("too-short", "too-short");
        assertThat(password.getErrorMessage()).isEqualTo("Password must be at least 10 characters long.");
        assertThat(password.isInvalid()).isTrue();
        assertThat(password.getValue()).isEmpty();
        assertThat(repeated.getValue()).isEmpty();

        setNewPassword(NEW_PASSWORD, NEW_PASSWORD + "x");
        assertThat(password.isInvalid()).isFalse();
        assertThat(repeated.getErrorMessage()).isEqualTo("The passwords do not match.");

        setNewPassword(NEW_PASSWORD, "");
        assertThat(repeated.getErrorMessage()).isEqualTo("Repeat the password.");

        assertThat(logIn("Sunfire", OLD_PASSWORD)).as("password unchanged").isEqualTo("Sunfire");
        assertThat(resets.findAll()).singleElement().extracting(PasswordReset::getUsedAt).isNull();

        setNewPassword(NEW_PASSWORD, NEW_PASSWORD);
        assertThat(heading()).isEqualTo("Password changed");
    }

    @Test
    void af9_adminDisabledAccount_passwordChangedButStaysDisabled() throws Exception {
        player.setEnabled(false);
        users.save(player);

        passwordReset.requestReset("Sunfire");
        assertThat(mailer.sent()).as("link sent to a disabled account").hasSize(1);
        navigate("reset-password?token=" + tokenFrom(mailer.last()), ResetPasswordView.class);
        setNewPassword(NEW_PASSWORD, NEW_PASSWORD);

        assertThat(heading()).isEqualTo("Password changed");
        assertThat(paragraphContaining("Your account is not active. Contact the administrator.")).isTrue();
        assertThat($(Button.class).withText("Go to login").exists()).isFalse();
        AppUser after = users.findById(player.getId()).orElseThrow();
        assertThat(after.isEnabled()).isFalse();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, after.getPasswordHash())).isTrue();
        assertThat(logIn("Sunfire", NEW_PASSWORD)).isNull();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_matchesUsernameOrEmailRegardlessOfCase() {
        for (String input : new String[] {"Sunfire", "SUNFIRE", "  sunfire  ", "sunfire@example.org",
                " SunFire@Example.ORG "}) {
            resets.deleteAll();
            mailer.reset();
            passwordReset.requestReset(input);
            assertThat(mailer.sent()).as(input).singleElement()
                    .extracting(RecordingMailer.Mail::to).isEqualTo("sunfire@example.org");
        }
        for (String input : new String[] {"sunfir", "sunfire@example.com", "example.org", ""}) {
            mailer.reset();
            passwordReset.requestReset(input);
            assertThat(mailer.sent()).as(input).isEmpty();
        }
    }

    @Test
    void br02_pagesDoNotRevealWhetherAnAccountExists() {
        requestOnForm("Sunfire");
        String known = pageText();
        test($(Button.class).withText("Send again").single()).click();
        String knownAgain = pageText();

        requestOnForm("nobody");
        String unknown = pageText();
        test($(Button.class).withText("Send again").single()).click();
        String unknownAgain = pageText();

        assertThat(unknown).isEqualTo(known);
        assertThat(unknownAgain).isEqualTo(knownAgain);
        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void br03_linkValidOneHourOnceNewestOnlyAndSeparateFromConfirmationLinks() throws Exception {
        passwordReset.requestReset("Sunfire");
        String token = tokenFrom(mailer.last());
        PasswordReset link = resets.findAll().getFirst();

        assertThat(Duration.between(link.getCreatedAt(), link.getExpiresAt())).isEqualTo(Duration.ofHours(1));
        assertThat(token).hasSizeGreaterThanOrEqualTo(22); // 128 bits in Base64
        assertThat(link.getTokenHash()).isEqualTo(sha256(token)).doesNotContain(token);

        // Expires after one hour.
        link.setCreatedAt(Instant.now().minus(Duration.ofMinutes(61)));
        link.setExpiresAt(Instant.now().minus(Duration.ofMinutes(1)));
        resets.save(link);
        navigate("reset-password?token=" + token, ResetPasswordView.class);
        assertThat(heading()).isEqualTo("Link expired");

        // A reset link does not confirm an email, and a confirmation link does not reset a password.
        AppUser pending = users.save(unconfirmedAccount("Newbie", "newbie@example.org"));
        confirmations.save(new EmailConfirmation(pending, sha256("confirmation-token-123456"), Instant.now(),
                Instant.now().plus(Duration.ofHours(24))));
        navigate("reset-password?token=confirmation-token-123456", ResetPasswordView.class);
        assertThat(heading()).isEqualTo("Link not valid");
        mailer.reset();
        passwordReset.requestReset("Newbie");
        navigate("register/confirm?token=" + tokenFrom(mailer.last()), ConfirmEmailView.class);
        assertThat(heading()).isEqualTo("Link not valid");
        assertThat(users.findById(pending.getId()).orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void br04_atMostOncePerMinuteAndFiveTimesPerDay() {
        passwordReset.requestReset("Sunfire");
        passwordReset.requestReset("Sunfire");
        assertThat(mailer.sent()).as("second request within a minute").hasSize(1);

        for (int i = 2; i <= 6; i++) {
            ageLinks(Duration.ofMinutes(2));
            passwordReset.requestReset("Sunfire");
        }
        assertThat(mailer.sent()).as("at most 5 per day").hasSize(PasswordResetService.MAX_LINKS_PER_DAY);

        ageLinks(Duration.ofHours(24));
        passwordReset.requestReset("Sunfire");
        assertThat(mailer.sent()).as("again after a day").hasSize(PasswordResetService.MAX_LINKS_PER_DAY + 1);
    }

    @Test
    void br05_passwordRulesAndStoredAsBcryptOnly(CapturedOutput output) {
        passwordReset.requestReset("Sunfire");
        String token = tokenFrom(mailer.last());
        navigate("reset-password?token=" + token, ResetPasswordView.class);

        setNewPassword("123456789", "123456789");
        assertThat($(PasswordField.class).withLabel("New password").single().getErrorMessage())
                .isEqualTo("Password must be at least 10 characters long.");

        String exactlyTen = "0123456789";
        setNewPassword(exactlyTen, exactlyTen);
        assertThat(heading()).isEqualTo("Password changed");
        String hash = users.findById(player.getId()).orElseThrow().getPasswordHash();
        assertThat(hash).startsWith("{bcrypt}").doesNotContain(exactlyTen);
        assertThat(passwordEncoder.matches(exactlyTen, hash)).isTrue();
        assertThat(output).doesNotContain(exactlyTen);
    }

    @Test
    void br06_unconfirmedAccountIsConfirmedAndEnabled() throws Exception {
        AppUser pending = users.save(unconfirmedAccount("Newbie", "newbie@example.org"));
        String confirmationToken = "open-confirmation-token-1";
        confirmations.save(new EmailConfirmation(pending, sha256(confirmationToken), Instant.now(),
                Instant.now().plus(Duration.ofHours(24))));
        assertThat(registration.awaitsConfirmation("Newbie")).isTrue();

        passwordReset.requestReset("newbie@example.org");
        navigate("reset-password?token=" + tokenFrom(mailer.last()), ResetPasswordView.class);
        setNewPassword(NEW_PASSWORD, NEW_PASSWORD);

        assertThat(paragraphContaining("You can log in now.")).isTrue();
        AppUser after = users.findById(pending.getId()).orElseThrow();
        assertThat(after.isEnabled()).isTrue();
        assertThat(after.getEmailConfirmedAt()).isNotNull();
        assertThat(confirmations.findAll()).singleElement()
                .extracting(EmailConfirmation::getInvalidatedAt).isNotNull();
        assertThat(logIn("Newbie", NEW_PASSWORD)).isEqualTo("Newbie");

        // Disabled later by an admin, it counts as disabled, not as unconfirmed:
        // the cleanup keeps it and the login page does not offer a confirmation link.
        after.setEnabled(false);
        after.setCreatedAt(Instant.now().minus(Duration.ofDays(30)));
        users.save(after);
        assertThat(registration.awaitsConfirmation("Newbie")).isFalse();
        assertThat(registration.deleteUnconfirmedAccounts()).isZero();
        navigate("register/confirm?token=" + confirmationToken, ConfirmEmailView.class);
        assertThat(users.findById(pending.getId()).orElseThrow().isEnabled()).isFalse();
    }

    @Test
    void br07_otherSessionsOfTheAccountAreLoggedOut() throws Exception {
        users.save(confirmedAccount("Other", "other@example.org", Role.PLAYER));
        MockHttpSession sunfireOnPhone = loggedInSession("Sunfire", OLD_PASSWORD);
        MockHttpSession sunfireOnLaptop = loggedInSession("sunfire", OLD_PASSWORD);
        MockHttpSession other = loggedInSession("Other", OLD_PASSWORD);
        MockHttpSession anonymous = new MockHttpSession();
        for (MockHttpSession session : new MockHttpSession[] {sunfireOnPhone, sunfireOnLaptop, other, anonymous}) {
            activeSessions.sessionCreated(new HttpSessionEvent(session));
        }

        passwordReset.requestReset("Sunfire");
        passwordReset.resetPassword(tokenFrom(mailer.last()), NEW_PASSWORD, NEW_PASSWORD);

        assertThat(sunfireOnPhone.isInvalid()).isTrue();
        assertThat(sunfireOnLaptop.isInvalid()).isTrue();
        assertThat(other.isInvalid()).isFalse();
        assertThat(anonymous.isInvalid()).isFalse();
        activeSessions.sessionDestroyed(new HttpSessionEvent(other));
        activeSessions.sessionDestroyed(new HttpSessionEvent(anonymous));
    }

    @Test
    void br08_ownerIsNotifiedAfterReset() {
        passwordReset.requestReset("Sunfire");
        passwordReset.resetPassword(tokenFrom(mailer.last()), NEW_PASSWORD, NEW_PASSWORD);

        assertThat(mailer.sent()).hasSize(2);
        assertThat(mailer.last().to()).isEqualTo("sunfire@example.org");
        assertThat(mailer.last().subject()).isEqualTo("Your password was changed");
        assertThat(mailer.last().body()).contains("contact the administrator").doesNotContain(NEW_PASSWORD);

        // Nothing is sent when the reset fails.
        mailer.reset();
        ageLinks(Duration.ofMinutes(2));
        passwordReset.requestReset("SUNFIRE");
        passwordReset.resetPassword(tokenFrom(mailer.last()), "short", "short");
        assertThat(mailer.sent()).hasSize(1);
    }

    @Test
    void br09_linksGoToStoredAddressAndPagesShowNoAccountData() {
        requestOnForm("SUNFIRE");
        assertThat(mailer.last().to()).isEqualTo("sunfire@example.org");
        assertPageShowsNoAccountData();

        test($(Button.class).withText("Send again").single()).click();
        assertPageShowsNoAccountData();

        navigate("reset-password?token=" + tokenFrom(mailer.last()), ResetPasswordView.class);
        assertPageShowsNoAccountData();
        setNewPassword(NEW_PASSWORD, NEW_PASSWORD);
        assertPageShowsNoAccountData();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void requestOnForm(String input) {
        navigate(ForgotPasswordView.class);
        test($(TextField.class).withLabel("Username or email").single()).setValue(input);
        test($(Button.class).withText("Send reset link").single()).click();
        assertThat(getCurrentView()).isInstanceOf(PasswordResetSentView.class);
    }

    private void setNewPassword(String password, String repeated) {
        test($(PasswordField.class).withLabel("New password").single()).setValue(password);
        test($(PasswordField.class).withLabel("Repeat password").single()).setValue(repeated);
        test($(Button.class).withText("Set password").single()).click();
    }

    /** Moves all reset links into the past, as if time had passed since they were sent. */
    private void ageLinks(Duration by) {
        resets.findAll().forEach(link -> {
            link.setCreatedAt(link.getCreatedAt().minus(by));
            resets.save(link);
        });
    }

    private void assertPageShowsNoAccountData() {
        assertThat(pageText()).doesNotContainIgnoringCase("sunfire");
    }

    private AppUser confirmedAccount(String username, String email, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(role);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode(OLD_PASSWORD));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }

    private AppUser unconfirmedAccount(String username, String email) {
        AppUser user = confirmedAccount(username, email, Role.PLAYER);
        user.setEnabled(false);
        user.setEmailConfirmedAt(null);
        return user;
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
        assertThat(matcher.find()).as("reset link in email").isTrue();
        return matcher.group(1);
    }

    private static String sha256(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    }

    /** Logs in through Spring Security's form login; returns the session (logged in or not). */
    private MockHttpSession loggedInSession(String username, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc().perform(post("/login").param("username", username).param("password", password).with(csrf()).session(session));
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).as("logged in as " + username).isNotNull();
        return session;
    }

    /** Returns the name of the logged-in user after a form login, or null if it failed. */
    private String logIn(String username, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc().perform(post("/login").param("username", username).param("password", password).with(csrf()).session(session));
        Object securityContext = session.getAttribute("SPRING_SECURITY_CONTEXT");
        return securityContext == null ? null : ((SecurityContext) securityContext).getAuthentication().getName();
    }

    private MockMvc mvc() {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
}
