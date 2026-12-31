package com.nassoman.aoe.usecases.uc037_change_password_and_email;

import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.EmailChange;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.profile.ConfirmEmailChangeView;
import com.nassoman.aoe.profile.MyAccountService;
import com.nassoman.aoe.profile.MyAccountView;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailChangeRepository;
import com.nassoman.aoe.security.ActiveSessions;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.EmailField;
import com.vaadin.flow.component.textfield.PasswordField;
import jakarta.servlet.http.HttpSessionEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-037: User Changes Their Password or Email Address
 * (spec/use-cases/use-case-037-change-password-and-email.md).
 */
@SpringBootTest
@WithMockUser(username = "Gunnar")
class UC037ChangePasswordAndEmail extends SpringBrowserlessTest {

    private static final String PASSWORD = "correct-horse-battery";
    private static final String NEW_PASSWORD = "tr0ub4dor-and-3";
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
    @Autowired EmailChangeRepository emailChanges;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired ActiveSessions sessions;
    @Autowired MyAccountService accounts;

    @BeforeEach
    void setUp() {
        tearDown();
        users.save(account("Gunnar", "gunnar@example.org"));
        users.save(account("Other", "other@example.org"));
        mailer.reset();
    }

    @AfterEach
    void tearDown() {
        emailChanges.deleteAll();
        for (String name : List.of("gunnar", "other", "admin2")) {
            users.findByUsernameKey(name).ifPresent(users::delete);
        }
    }

    // --- Main flow: password ----------------------------------------------------------------

    @Test
    void mainFlow_steps1to2_changePassword() {
        navigate(MyAccountView.class);
        changePassword(PASSWORD, NEW_PASSWORD, NEW_PASSWORD);

        AppUser user = gunnar();
        assertThat(passwordEncoder.matches(NEW_PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(notifications()).contains("Password changed. Your other sessions were logged out.");
        assertThat(field("Current password").getValue()).isEmpty(); // the form is cleared
        // BR-04: a notice to the account's address
        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("gunnar@example.org");
            assertThat(mail.subject()).isEqualTo("Your password was changed");
            assertThat(mail.body()).contains("Hello Gunnar,").contains("/forgot-password");
        });
    }

    @Test
    void br03_otherSessionsAreLoggedOutButNotTheOneThatChanged() {
        MockHttpSession mine = loggedInSession("Gunnar");
        MockHttpSession other = loggedInSession("Gunnar");
        MockHttpSession someoneElse = loggedInSession("Other");

        var result = accounts.changePassword("Gunnar", PASSWORD, NEW_PASSWORD, NEW_PASSWORD, mine.getId());

        assertThat(result).isInstanceOf(MyAccountService.PasswordResult.Changed.class);
        assertThat(mine.isInvalid()).isFalse();
        assertThat(other.isInvalid()).isTrue();
        assertThat(someoneElse.isInvalid()).isFalse();
        sessions.sessionDestroyed(new HttpSessionEvent(mine));
        sessions.sessionDestroyed(new HttpSessionEvent(someoneElse));
    }

    // --- Main flow: email address -----------------------------------------------------------

    @Test
    void mainFlow_steps3to6_changeEmailByLink() {
        navigate(MyAccountView.class);
        changeEmail("  Gunnar.New@Example.ORG ", PASSWORD);

        // Step 4: a link to the new address; the current one stays (BR-07)
        assertThat(gunnar().getEmail()).isEqualTo("gunnar@example.org");
        RecordingMailer.Mail link = mailer.last();
        assertThat(link.to()).isEqualTo("gunnar.new@example.org"); // BR-05: lower case
        assertThat(link.subject()).isEqualTo("Confirm your new email address for Ashes of Empire");
        assertThat(link.body()).contains("http://localhost:8080/account/confirm-email?token=").contains("24 hours");
        assertThat(notifications()).anyMatch(n -> n.startsWith("We sent a link to gunnar.new@example.org."));
        assertThat(paragraphs()).contains("Waiting for confirmation of gunnar.new@example.org.");
        // BR-06: only the hash is stored
        EmailChange stored = emailChanges.findAll().getFirst();
        assertThat(stored.getTokenHash()).hasSize(64).isNotEqualTo(token(link));
        assertThat(Duration.between(stored.getCreatedAt(), stored.getExpiresAt())).isEqualTo(Duration.ofHours(24));

        // the account page shows the pending address on the next visit too
        navigate(MyAccountView.class);
        assertThat(paragraphs()).contains("Waiting for confirmation of gunnar.new@example.org.");

        // Steps 5–6
        mailer.reset();
        navigate("account/confirm-email?token=" + token(link), ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Email address changed");
        assertThat(paragraphs()).contains("Your account now uses gunnar.new@example.org.");
        assertThat(gunnar().getEmail()).isEqualTo("gunnar.new@example.org");
        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("gunnar@example.org"); // BR-07: the old address
            assertThat(mail.subject()).isEqualTo("Your email address was changed");
            assertThat(mail.body()).contains("g•••@example.org").doesNotContain("gunnar.new@");
        });

        // no pending change left; the link is used up (AF-5)
        navigate(MyAccountView.class);
        assertThat(paragraphs()).doesNotContain("Waiting for confirmation of gunnar.new@example.org.");
        navigate("account/confirm-email?token=" + token(link), ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Link not valid");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_wrongCurrentPassword() {
        navigate(MyAccountView.class);
        changePassword("wrong-password-1", NEW_PASSWORD, NEW_PASSWORD);
        assertThat(error("Current password", 0)).isEqualTo("The current password is not correct.");
        assertThat(passwordEncoder.matches(PASSWORD, gunnar().getPasswordHash())).isTrue();

        changeEmail("new@example.org", "wrong-password-1");
        assertThat(error("Current password", 1)).isEqualTo("The current password is not correct.");
        assertThat(emailChanges.count()).isZero();
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af2_br02_br05_invalidInput() {
        navigate(MyAccountView.class);
        changePassword("", "", "");
        assertThat(error("Current password", 0)).isEqualTo("Enter your current password.");
        assertThat(error("New password", 0)).isEqualTo("Enter a password.");
        assertThat(error("Repeat new password", 0)).isEqualTo("Repeat the password.");

        changePassword(PASSWORD, "short", "short");
        assertThat(error("New password", 0)).contains("10");
        changePassword(PASSWORD, NEW_PASSWORD, NEW_PASSWORD + "x");
        assertThat(error("Repeat new password", 0)).isEqualTo("The passwords do not match.");
        changePassword(PASSWORD, PASSWORD, PASSWORD);
        assertThat(error("New password", 0)).isEqualTo("The new password must differ from the current one.");

        changeEmail("", "");
        assertThat(emailField().getErrorMessage()).isEqualTo("Enter your email address.");
        assertThat(error("Current password", 1)).isEqualTo("Enter your current password.");
        changeEmail("not-an-address", PASSWORD);
        assertThat(emailField().getErrorMessage()).isEqualTo("This is not a valid email address.");
        changeEmail("GUNNAR@example.org", PASSWORD);
        assertThat(emailField().getErrorMessage()).isEqualTo("This is already your email address.");

        assertThat(passwordEncoder.matches(PASSWORD, gunnar().getPasswordHash())).isTrue();
        assertThat(emailChanges.count()).isZero();
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af3_br08_addressOfAnotherAccount() {
        var result = accounts.requestEmailChange("Gunnar", "Other@example.org", PASSWORD);

        // the same answer as for a free address
        assertThat(result).isEqualTo(new MyAccountService.EmailResult.Sent("other@example.org"));
        assertThat(emailChanges.count()).isZero();
        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("other@example.org");
            assertThat(mail.subject()).isEqualTo("Your email address was entered for another account");
            assertThat(mail.body()).doesNotContain("Gunnar");
        });

        // at most once a day
        mailer.reset();
        assertThat(accounts.requestEmailChange("Gunnar", "other@example.org", PASSWORD))
                .isInstanceOf(MyAccountService.EmailResult.Sent.class);
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af4_br06_oneLinkAMinuteAndANewLinkReplacesTheOld() {
        accounts.requestEmailChange("Gunnar", "first@example.org", PASSWORD);
        RecordingMailer.Mail first = mailer.last();

        assertThat(accounts.requestEmailChange("Gunnar", "second@example.org", PASSWORD))
                .isInstanceOf(MyAccountService.EmailResult.TooSoon.class);
        assertThat(mailer.sent()).hasSize(1);

        olderBy(Duration.ofMinutes(2));
        accounts.requestEmailChange("Gunnar", "second@example.org", PASSWORD);
        RecordingMailer.Mail second = mailer.last();
        assertThat(second.to()).isEqualTo("second@example.org");

        navigate("account/confirm-email?token=" + token(first), ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Link not valid"); // replaced
        navigate("account/confirm-email?token=" + token(second), ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Email address changed");
        assertThat(gunnar().getEmail()).isEqualTo("second@example.org");
    }

    @Test
    void af4_theAccountPageAsksToWait() {
        navigate(MyAccountView.class);
        changeEmail("first@example.org", PASSWORD);
        changeEmail("second@example.org", PASSWORD);
        assertThat(notifications()).contains("Please wait before requesting another email.");
    }

    @Test
    void af5_expiredOrUnknownLink() {
        accounts.requestEmailChange("Gunnar", "new@example.org", PASSWORD);
        String token = token(mailer.last());
        olderBy(Duration.ofHours(25));

        navigate("account/confirm-email?token=" + token, ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Link expired");
        assertThat(gunnar().getEmail()).isEqualTo("gunnar@example.org");

        navigate("account/confirm-email?token=nonsense", ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Link not valid");
        navigate("account/confirm-email", ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Link not valid");
    }

    @Test
    void af6_addressTakenInTheMeantime() {
        accounts.requestEmailChange("Gunnar", "wanted@example.org", PASSWORD);
        String token = token(mailer.last());
        users.save(account("Admin2", "wanted@example.org"));

        navigate("account/confirm-email?token=" + token, ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Address already in use");
        assertThat(gunnar().getEmail()).isEqualTo("gunnar@example.org");
        assertThat(emailChanges.findAll().getFirst().getUsedAt()).isNotNull(); // used up
    }

    @Test
    void af7_mailFailure() {
        mailer.setFailing(true);
        assertThat(accounts.requestEmailChange("Gunnar", "new@example.org", PASSWORD))
                .isInstanceOf(MyAccountService.EmailResult.MailFailed.class);
        assertThat(emailChanges.count()).isZero();

        // the user can try again at once
        mailer.setFailing(false);
        assertThat(accounts.requestEmailChange("Gunnar", "new@example.org", PASSWORD))
                .isInstanceOf(MyAccountService.EmailResult.Sent.class);

        // a failed password notice keeps the change
        mailer.setFailing(true);
        assertThat(accounts.changePassword("Gunnar", PASSWORD, NEW_PASSWORD, NEW_PASSWORD, null))
                .isInstanceOf(MyAccountService.PasswordResult.Changed.class);
        assertThat(passwordEncoder.matches(NEW_PASSWORD, gunnar().getPasswordHash())).isTrue();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    @WithAnonymousUser
    void br09_theLinkWorksWithoutALogin() {
        accounts.requestEmailChange("Gunnar", "new@example.org", PASSWORD);
        navigate("account/confirm-email?token=" + token(mailer.last()), ConfirmEmailChangeView.class);
        assertThat(heading()).isEqualTo("Email address changed");
        assertThat(gunnar().getEmail()).isEqualTo("new@example.org");
    }

    @Test
    @WithMockUser(username = "Admin2", roles = "ADMIN")
    void br10_theAdminChangesTheirOwnPasswordToo() {
        AppUser admin = account("Admin2", "admin2@example.org");
        admin.setRole(Role.ADMIN);
        users.save(admin);
        navigate(MyAccountView.class);
        changePassword(PASSWORD, NEW_PASSWORD, NEW_PASSWORD);
        assertThat(passwordEncoder.matches(NEW_PASSWORD,
                users.findByUsernameKey("admin2").orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void br05_br06_nothingChangesBeforeTheLink() {
        accounts.requestEmailChange("Gunnar", "new@example.org", PASSWORD);
        assertThat(gunnar().getEmail()).isEqualTo("gunnar@example.org");
        // the old address still works for the password reset (UC-030) and other notices
        assertThat(users.findByEmail("gunnar@example.org")).isPresent();
        assertThat(users.findByEmail("new@example.org")).isEmpty();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void changePassword(String current, String password, String repeated) {
        test(field("Current password", 0)).setValue(current);
        test($(PasswordField.class).withLabel("New password").single()).setValue(password);
        test($(PasswordField.class).withLabel("Repeat new password").single()).setValue(repeated);
        test($(Button.class).withText("Change password").single()).click();
    }

    private void changeEmail(String email, String password) {
        test(emailField()).setValue(email);
        test(field("Current password", 1)).setValue(password);
        test($(Button.class).withText("Change email address").single()).click();
    }

    private PasswordField field(String label) {
        return field(label, 0);
    }

    private PasswordField field(String label, int index) {
        return $(PasswordField.class).withLabel(label).all().get(index);
    }

    private String error(String label, int index) {
        PasswordField field = field(label, index);
        return field.isInvalid() ? field.getErrorMessage() : null;
    }

    private EmailField emailField() {
        return $(EmailField.class).withLabel("New email address").single();
    }

    private String heading() {
        return $(H1.class).single().getText();
    }

    private List<String> paragraphs() {
        return $(Paragraph.class).all().stream().filter(Paragraph::isVisible).map(Paragraph::getText).toList();
    }

    private List<String> notifications() {
        return $(Notification.class).all().stream().map(n -> test(n).getText()).toList();
    }

    private AppUser gunnar() {
        return users.findByUsernameKey("gunnar").orElseThrow();
    }

    /** Moves the pending changes back in time. */
    private void olderBy(Duration age) {
        for (EmailChange change : emailChanges.findAll()) {
            change.setCreatedAt(change.getCreatedAt().minus(age));
            change.setExpiresAt(change.getExpiresAt().minus(age));
            emailChanges.save(change);
        }
    }

    private MockHttpSession loggedInSession(String username) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                UsernamePasswordAuthenticationToken.authenticated(username, null, List.of())));
        sessions.sessionCreated(new HttpSessionEvent(session));
        return session;
    }

    private static String token(RecordingMailer.Mail mail) {
        Matcher matcher = TOKEN.matcher(mail.body());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private AppUser account(String username, String email) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(Role.USER);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }
}
