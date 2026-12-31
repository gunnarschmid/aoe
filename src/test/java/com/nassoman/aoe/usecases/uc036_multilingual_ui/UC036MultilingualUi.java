package com.nassoman.aoe.usecases.uc036_multilingual_ui;

import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.i18n.Languages;
import com.nassoman.aoe.i18n.NewsText;
import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.profile.MyAccountView;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.model.settings.AppSetting;
import com.nassoman.aoe.passwordreset.PasswordResetService;
import com.nassoman.aoe.registration.RegistrationForm;
import com.nassoman.aoe.registration.RegistrationService;
import com.nassoman.aoe.repository.settings.AppSettingRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.ui.BrowserTime;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.server.VaadinSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-036: Multilingual User Interface (spec/use-cases/use-case-036-multilingual-ui.md).
 */
@SpringBootTest
class UC036MultilingualUi extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    @Autowired AppUserRepository users;
    @Autowired RecordingMailer mailer;
    @Autowired RegistrationService registration;
    @Autowired PasswordResetService passwordReset;
    @Autowired EmailConfirmationRepository links;
    @Autowired PasswordResetRepository resetLinks;
    @Autowired AppSettingRepository settingsRepository;

    @BeforeEach
    void setUp() {
        users.findByUsernameKey("gunnar").ifPresent(users::delete);
        users.save(account("Gunnar", null));
    }

    @AfterEach
    void tearDown() {
        links.deleteAll();
        resetLinks.deleteAll();
        users.findByUsernameKey("gunnar").ifPresent(users::delete);
        users.findByUsernameKey("dora").ifPresent(users::delete);
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Gunnar")
    void mainFlow_chooseGermanOnTheAccountPage() {
        // Steps 1–2: "My account" on the start page opens the account page
        navigate(StartView.class);
        test($(Button.class).withText("My account").single()).click();
        assertThat(getCurrentView()).isInstanceOf(MyAccountView.class);
        assertThat(heading()).isEqualTo("My account");
        assertThat($(Paragraph.class).all()).extracting(p -> p.getElement().getTextRecursively())
                .contains("UsernameGunnar", "Emailgunnar@example.org");

        // Step 3: the language in effect is shown, under its own name (BR-10)
        Select<Locale> language = language();
        assertThat(language.getValue()).isEqualTo(Languages.ENGLISH);
        assertThat(language.getListDataView().getItems().map(Languages::nameOf)).containsExactly("English", "Deutsch");

        // Steps 4–5: stored at once and the page is shown in German (BR-05)
        test(language).selectItem("Deutsch");
        assertThat(users.findByUsernameKey("gunnar").orElseThrow().getLanguage()).isEqualTo("de");
        assertThat(UI.getCurrent().getLocale()).isEqualTo(Languages.GERMAN);
        assertThat(VaadinSession.getCurrent().getLocale()).isEqualTo(Languages.GERMAN);
        assertThat(heading()).isEqualTo("Mein Konto");
        assertThat(language().getLabel()).isEqualTo("Sprache");
        assertThat(notifications()).contains("Sprache gespeichert: Deutsch.");

        // Step 6: other pages follow
        navigate(StartView.class);
        assertThat(heading()).isEqualTo("Willkommen");
        assertThat($(Button.class).withText("Mein Konto").exists()).isTrue();

        // and back to English
        navigate(MyAccountView.class);
        test(language()).selectItem("English");
        assertThat(users.findByUsernameKey("gunnar").orElseThrow().getLanguage()).isEqualTo("en");
        assertThat(heading()).isEqualTo("My account");
    }

    @Test
    @WithMockUser(username = "Gunnar")
    void mainFlow_step7_aStoredLanguageAppliesOnTheNextVisit() {
        users.save(users.findByUsernameKey("gunnar").map(u -> {
            u.setLanguage("de");
            return u;
        }).orElseThrow());
        // a new UI, as after a login on another device
        assertThat(setupResolves("en-US,en;q=0.9")).isEqualTo(Languages.GERMAN);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_visitorsGetTheirBrowserLanguageElseEnglish() {
        assertThat(Languages.fromAcceptLanguage("de-DE,de;q=0.9,en;q=0.8")).isEqualTo(Languages.GERMAN);
        assertThat(Languages.fromAcceptLanguage("de-AT")).isEqualTo(Languages.GERMAN);
        assertThat(Languages.fromAcceptLanguage("en-GB,en;q=0.9,de;q=0.8")).isEqualTo(Languages.ENGLISH);
        // BR-03: the first offered language in the browser's order
        assertThat(Languages.fromAcceptLanguage("fr-FR,fr;q=0.9,de;q=0.7,en;q=0.5")).isEqualTo(Languages.GERMAN);
        assertThat(Languages.fromAcceptLanguage("fr-FR,es;q=0.5")).isEqualTo(Languages.ENGLISH);
        assertThat(Languages.fromAcceptLanguage(null)).isEqualTo(Languages.ENGLISH);
        assertThat(Languages.fromAcceptLanguage("")).isEqualTo(Languages.ENGLISH);
        assertThat(Languages.fromAcceptLanguage(";;;q=nonsense")).isEqualTo(Languages.ENGLISH);
    }

    @Test
    @WithMockUser(username = "Gunnar")
    void af1_br04_anAccountWithoutLanguageFollowsTheBrowser() {
        assertThat(setupResolves("de-DE,de;q=0.9")).isEqualTo(Languages.GERMAN);
        assertThat(setupResolves("en-US")).isEqualTo(Languages.ENGLISH);
        assertThat(setupResolves(null)).isEqualTo(Languages.ENGLISH);
    }

    @Test
    void af1_theStartPageOfAVisitorInGerman() {
        // as the language setup does for a browser that prefers German
        VaadinSession.getCurrent().setLocale(Languages.GERMAN);
        UI.getCurrent().setLocale(Languages.GERMAN);
        navigate(StartView.class);
        UI.getCurrent().refreshCurrentRoute(true); // the test UI starts on this page, drawn in English
        assertThat(heading()).isEqualTo("Willkommen");
        assertThat($(Button.class).withText("Anmelden").exists()).isTrue();
    }

    @Test
    void af2_br09_signUpStoresTheBrowserLanguageAndMailsInIt() {
        AppSetting open = settingsRepository.findById(AppSetting.REGISTRATION_OPEN)
                .orElseGet(() -> new AppSetting(AppSetting.REGISTRATION_OPEN, "true"));
        open.update("true", null, Instant.now());
        settingsRepository.save(open);
        mailer.reset();
        VaadinSession.getCurrent().setLocale(Languages.GERMAN);
        UI.getCurrent().setLocale(Languages.GERMAN);

        registration.register(new RegistrationForm("Dora", "dora@example.org", "correct-horse-battery", "correct-horse-battery"));

        assertThat(users.findByUsernameKey("dora").orElseThrow().getLanguage()).isEqualTo("de");
        assertThat(mailer.last().subject()).isEqualTo("Bestätige dein Konto bei Ashes of Empire");
    }

    @Test
    void br09_mailsGoOutInTheAccountsLanguage() {
        users.save(users.findByUsernameKey("gunnar").map(u -> {
            u.setLanguage("de");
            return u;
        }).orElseThrow());
        mailer.reset();
        // the request comes from an English page, but the account reads German
        passwordReset.requestReset("Gunnar");
        assertThat(mailer.last().subject()).isEqualTo("Setze dein Passwort bei Ashes of Empire zurück");

        // without a stored language: the requester's (UC-030 allows one link a minute)
        resetLinks.deleteAll();
        users.save(users.findByUsernameKey("gunnar").map(u -> {
            u.setLanguage(null);
            return u;
        }).orElseThrow());
        mailer.reset();
        passwordReset.requestReset("Gunnar");
        assertThat(mailer.last().subject()).isEqualTo("Reset your Ashes of Empire password");
    }

    @Test
    void af3_aMissingGermanTextFallsBackToEnglish() {
        assertThat(Texts.t(Languages.GERMAN, "test.onlyEnglish")).isEqualTo("Only in English");
        assertThat(Texts.t(Languages.GERMAN, "no.such.key")).isEqualTo("no.such.key");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_englishIsTheDefault() {
        assertThat(Languages.OFFERED).containsExactly(Languages.ENGLISH, Languages.GERMAN);
        assertThat(Languages.supported(Locale.FRENCH)).isEqualTo(Languages.ENGLISH);
        assertThat(Languages.supported(Locale.GERMANY)).isEqualTo(Languages.GERMAN);
        // no UI and no session: English, never the server's own locale
        assertThat(Texts.t("start.welcome")).isEqualTo("Welcome");
    }

    @Test
    void br02_termsAndNamesStayUnchanged() {
        assertThat(Texts.t(Languages.GERMAN, "news.revolt", "Crab", 3)).isEqualTo("Aufstand auf Crab: 3 PDU zerstört.");
        assertThat(Texts.t(Languages.GERMAN, "start.hallOfFame")).isEqualTo("Hall of Fame");
        assertThat(Texts.t(Languages.GERMAN, "news.vote.abortProposed")).contains("GNP");
    }

    @Test
    void br06_datesAndNumbersInTheLanguagesWay() {
        Instant deadline = Instant.parse("2027-01-01T15:00:00Z");
        assertThat(BrowserTime.format(deadline, ZoneOffset.UTC, Languages.ENGLISH)).isEqualTo("Fri 1 Jan 2027, 15:00");
        assertThat(BrowserTime.format(deadline, ZoneOffset.UTC, Languages.GERMAN)).isEqualTo("Fr. 1. Jan. 2027, 15:00");
        assertThat(Texts.t(Languages.GERMAN, "news.revolt", "Crab", 1234)).contains(" 1234 PDU");
        assertThat(Texts.t(Languages.GERMAN, "test.number", new java.math.BigDecimal("12.50"))).isEqualTo("12,50");
        assertThat(Texts.t(Languages.ENGLISH, "test.number", new java.math.BigDecimal("12.50"))).isEqualTo("12.50");
        // a number used plainly and in a plural in the same text
        assertThat(Texts.t(Languages.ENGLISH, "test.plural", 1, 1500)).isEqualTo("1 turn of 1500");
        assertThat(Texts.t(Languages.GERMAN, "test.plural", 3, 1500)).isEqualTo("3 Züge von 1500");
    }

    @Test
    void br07_br08_systemNewsInTheReadersLanguageWithAnEnglishBody() {
        NewsItem conquest = new NewsItem();
        NewsText.apply(conquest, "news.conquest", "Crab", NewsText.text("news.theNeutrals"));
        assertThat(conquest.getBody()).isEqualTo("Crab falls to the neutrals."); // the bots read this (BR-08)
        assertThat(NewsText.render(conquest, Languages.ENGLISH)).isEqualTo("Crab falls to the neutrals.");
        assertThat(NewsText.render(conquest, Languages.GERMAN)).isEqualTo("Crab fällt an die Neutralen.");

        // nested texts with numbers, and plurals
        NewsItem vote = new NewsItem();
        NewsText.apply(vote, "news.vote.ruleResult", "Fleets fly faster?", NewsText.text("news.vote.ruleAccepted", 5, 3));
        assertThat(vote.getBody()).isEqualTo("Rule question \"Fleets fly faster?\": accepted, 5 to 3.");
        assertThat(NewsText.render(vote, Languages.GERMAN)).isEqualTo("Regelfrage „Fleets fly faster?“: angenommen, 5 zu 3.");
        assertThat(NewsText.english("news.gameEnd", NewsText.text("news.gameEnd.gmAbort"), NewsText.text("news.gameEnd.noWinner"),
                "1. Ruler 1 (GNP 12)", 1)).endsWith("The game lasted 1 turn.");
        assertThat(NewsText.english("news.gameEnd", NewsText.text("news.gameEnd.gmAbort"), NewsText.text("news.gameEnd.noWinner"),
                "1. Ruler 1 (GNP 12)", 12)).endsWith("The game lasted 12 turns.");

        // older items, and items written by players or the game master, are shown as stored
        NewsItem written = new NewsItem();
        written.setBody("Long live the Empire!");
        assertThat(NewsText.render(written, Languages.GERMAN)).isEqualTo("Long live the Empire!");
    }

    @Test
    void br07_timesInNewsFollowTheReader() {
        NewsItem item = new NewsItem();
        NewsText.apply(item, "test.deadline", NewsText.time(Instant.parse("2027-01-01T15:00:00Z")));
        assertThat(NewsText.render(item, Languages.GERMAN)).startsWith("Abgabe: Fr. 1. Jan. 2027");
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void br11_theAdminHasAnAccountPageToo() {
        users.findByUsernameKey("admin").orElseGet(() -> users.save(account("admin", null)));
        navigate(StartView.class);
        assertThat($(Button.class).withText("My account").exists()).isTrue();
        navigate(MyAccountView.class);
        assertThat(heading()).isEqualTo("My account");
    }

    // --- Helpers ----------------------------------------------------------------------------

    @Autowired com.nassoman.aoe.i18n.LanguageResolver resolver;

    private Locale setupResolves(String acceptLanguage) {
        return resolver.resolve(acceptLanguage);
    }

    @SuppressWarnings("unchecked")
    private Select<Locale> language() {
        return $(Select.class).single();
    }

    private String heading() {
        return $(H1.class).single().getText();
    }

    private java.util.List<String> notifications() {
        return $(Notification.class).all().stream().map(n -> test(n).getText()).toList();
    }

    private static AppUser account(String username, String language) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(username.toLowerCase() + "@example.org");
        user.setRole(username.equals("admin") ? Role.ADMIN : Role.USER);
        user.setEnabled(true);
        user.setPasswordHash("{noop}x");
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        user.setLanguage(language);
        return user;
    }
}
