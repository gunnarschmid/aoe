package com.nassoman.aoe.usecases.uc032_admin_manage_accounts;

import com.nassoman.aoe.accounts.AccountAdminService;
import com.nassoman.aoe.accounts.AccountAdminService.Result;
import com.nassoman.aoe.accounts.AccountRow;
import com.nassoman.aoe.accounts.AccountStatus;
import com.nassoman.aoe.accounts.AccountView;
import com.nassoman.aoe.accounts.AccountsView;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEmpiresService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.registration.RegistrationService;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.security.ActiveSessions;
import com.nassoman.aoe.security.AppUserDetailsService;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

/**
 * UC-032: Admin Manages Accounts (spec/use-cases/use-case-032-admin-manage-accounts.md).
 * <p>
 * "boss" is the admin. Hydra runs the running game "Dawn" with Alpha … Hotel as players 1 … 8.
 * Nova has no part in any game, Pending has not confirmed their email, Quiet is disabled.
 */
@SpringBootTest
@WithMockUser(username = "boss", roles = "ADMIN")
@ExtendWith(OutputCaptureExtension.class)
class UC032AdminManageAccounts extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired AccountAdminService service;
    @Autowired RecordingMailer mailer;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired GameEndService ending;
    @Autowired GameEmpiresService empireService;
    @Autowired WaitingListService waitingList;
    @Autowired RegistrationService registration;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean GameRepository games;
    @MockitoSpyBean ActiveSessions sessions;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        users.save(admin("boss"));
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        users.save(account("Nova"));
        AppUser pending = account("Pending");
        pending.setEnabled(false);
        pending.setEmailConfirmedAt(null);
        users.save(pending);
        AppUser quiet = account("Quiet");
        quiet.setEnabled(false);
        users.save(quiet);
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
        mailer.reset();
        mailer.setFailing(false);
    }

    @AfterEach
    void cleanUp() {
        reset(games, sessions);
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "secret_message", "spy_report", "combat_participant",
                "combat_report", "political_points_order", "rename_order", "home_planet_order", "relation_order",
                "cargo_order", "flight_order", "production_order", "vote_ballot", "order_sheet", "gnp_entry", "news_item",
                "vote", "cargo_shipment", "fleet", "political_relation", "empire_turn_state", "planet_turn_state")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("UPDATE game SET winner_empire_id = NULL");
        for (String table : List.of("game_turn", "seat_departure", "empire", "game", "home_planet_preference", "waiting_list_entry",
                "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_findAnAccountAndDisableIt(CapturedOutput output) {
        navigate(StartView.class);
        test($(Button.class).withText("Accounts").single()).click();
        assertThat(getCurrentView()).isInstanceOf(AccountsView.class);

        // 1. every account but the admin's
        assertThat(rows()).extracting(AccountRow::username).containsExactly("Alpha", "Bravo", "Charlie", "Delta", "Echo",
                "Foxtrot", "Golf", "Hotel", "Hydra", "Nova", "Pending", "Quiet");
        assertThat(row("Alpha").parts()).isEqualTo("Plays " + gameNumber);
        assertThat(row("Hydra").parts()).isEqualTo("Runs " + gameNumber);
        assertThat(row("Nova").parts()).isEqualTo("—");
        assertThat(row("Pending").status()).isEqualTo(AccountStatus.AWAITING_CONFIRMATION);
        assertThat(row("Quiet").status()).isEqualTo(AccountStatus.DISABLED);
        Grid<AccountRow> grid = grid();
        assertThat(test(grid).getCellText(0, 1)).isEqualTo("alpha@example.org");
        assertThat(test(grid).getCellText(0, 2)).isEqualTo("Active");

        // 2.–3. search and filter
        test($(TextField.class).single()).setValue("ALP");
        assertThat(visibleRows()).extracting(AccountRow::username).containsExactly("Alpha");
        test($(TextField.class).single()).setValue("quiet@");
        assertThat(visibleRows()).extracting(AccountRow::username).containsExactly("Quiet");
        test($(TextField.class).single()).clear();
        @SuppressWarnings("unchecked")
        Select<AccountStatus> status = $(Select.class).single();
        status.setValue(AccountStatus.DISABLED);
        assertThat(visibleRows()).extracting(AccountRow::username).containsExactly("Quiet");
        status.clear();

        // 4.–5. the account and its parts
        RouterLink alphaLink = (RouterLink) test(grid).getCellComponent(0, 0);
        assertThat(alphaLink.getText()).isEqualTo("Alpha");
        openAccount("Alpha");
        assertThat(text()).contains("StatusActive", "Emailalpha@example.org", "Seats", "Game " + gameNumber + ": Dawn",
                " · player 1 · Active", "Games run as game master", "Hall of Fame");
        assertThat(buttons()).containsExactly("Disable", "Delete");

        // 6. disable with a message
        click("Disable");
        test($(TextArea.class).single()).setValue("Please stop the spam.");
        clickInDialog("Disable");

        assertThat(user("Alpha").isEnabled()).isFalse(); // 7.
        verify(sessions).endSessionsOf("Alpha");
        RecordingMailer.Mail mail = mailer.last(); // 8.
        assertThat(mail.to()).isEqualTo("alpha@example.org");
        assertThat(mail.subject()).isEqualTo("Your Ashes of Empire account has been disabled");
        assertThat(mail.body()).contains("You can no longer log in.", "Message from the administrator:", "Please stop the spam.");
        assertThat(lastNotification()).isEqualTo("Account Alpha disabled."); // 9.
        assertThat(text()).contains("StatusDisabled");
        assertThat(output).contains("Admin boss changed account Alpha (id " + user("Alpha").getId() + "): DISABLE"); // BR-09
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_reEnableADisabledAccount() {
        openAccount("Quiet");
        assertThat(buttons()).containsExactly("Enable", "Delete");
        click("Enable");
        clickInDialog("Enable");

        assertThat(user("Quiet").isEnabled()).isTrue();
        assertThat(mailer.last().subject()).isEqualTo("Your Ashes of Empire account is active again");
        assertThat(mailer.last().body()).contains("/login");
        assertThat(lastNotification()).isEqualTo("Account Quiet enabled.");
        assertThat(text()).contains("StatusActive");
        verify(sessions, never()).endSessionsOf(any());
    }

    @Test
    void af1_theSeatsComeBack() {
        AppUser alpha = user("Alpha");
        assertThat(service.disable("boss", alpha.getId(), AccountStatus.ACTIVE, "")).isInstanceOf(Result.Done.class);
        assertThat(setup.overview(gameNumber).orElseThrow().empires().getFirst().accountDisabled()).isTrue();

        assertThat(service.enable("boss", alpha.getId(), AccountStatus.DISABLED)).isInstanceOf(Result.Done.class);

        assertThat(setup.overview(gameNumber).orElseThrow().empires().getFirst())
                .satisfies(seat -> assertThat(seat.username()).isEqualTo("Alpha"))
                .satisfies(seat -> assertThat(seat.accountDisabled()).isFalse());
    }

    @Test
    void af2_confirmAnEmailByHand() {
        registration.resendForUsername("Pending"); // an open link
        mailer.reset();
        openAccount("Pending");
        assertThat(buttons()).containsExactly("Confirm email", "Send confirmation link again", "Delete");

        click("Confirm email");
        clickInDialog("Confirm email");

        AppUser pending = user("Pending");
        assertThat(pending.isEnabled()).isTrue();
        assertThat(pending.getEmailConfirmedAt()).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM email_confirmation WHERE user_id = ? AND invalidated_at IS NULL",
                Integer.class, pending.getId())).as("the open link is used up").isZero();
        assertThat(mailer.last().subject()).isEqualTo("Your email address has been confirmed");
        assertThat(mailer.last().body()).contains("/login");
        assertThat(lastNotification()).isEqualTo("Email of Pending confirmed.");
        assertThat(text()).contains("StatusActive");
    }

    @Test
    void af3_resendTheConfirmationLink() {
        openAccount("Pending");
        click("Send confirmation link again");

        assertThat(mailer.last().to()).isEqualTo("pending@example.org");
        assertThat(mailer.last().body()).contains("/register/confirm?token=");
        assertThat(lastNotification()).isEqualTo("Confirmation link sent to pending@example.org.");

        click("Send confirmation link again");
        assertThat(lastNotification()).as("UC-028 BR-09").startsWith("A link was sent less than a minute ago");
    }

    @Test
    void af4_deleteAnAccountThatNeverTookPart() {
        waitingList.join("Nova", WaitingListType.NEW_GAME, List.of(3));
        long id = user("Nova").getId();
        openAccount("Nova");
        click("Delete");
        assertThat(dialogText()).contains("never took part in a game and will be deleted completely");
        test($(TextField.class).single()).setValue("Nova");
        test($(TextArea.class).single()).setValue("As you asked.");
        clickInDialog("Delete");

        assertThat(users.findById(id)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM waiting_list_entry WHERE user_id = ?", Integer.class, id)).isZero();
        assertThat(mailer.last().to()).isEqualTo("nova@example.org");
        assertThat(mailer.last().subject()).isEqualTo("Your Ashes of Empire account has been deleted");
        assertThat(mailer.last().body()).contains("As you asked.");
        verify(sessions).endSessionsOf("Nova");
        assertThat(lastNotification()).isEqualTo("Account Nova deleted.");
        assertThat(getCurrentView()).isInstanceOf(AccountsView.class);
    }

    @Test
    void af4_br07_deleteAPlayerAnonymizesTheAccount() {
        long id = user("Alpha").getId();
        openAccount("Alpha");
        click("Delete");
        assertThat(dialogText()).contains("will be anonymized", "former player");
        test($(TextField.class).single()).setValue("Alpha");
        clickInDialog("Delete");

        AppUser former = users.findById(id).orElseThrow();
        assertThat(former.isAnonymized()).isTrue();
        assertThat(former.isEnabled()).isFalse();
        assertThat(former.getPasswordHash()).isNull();
        assertThat(former.getUsername()).isEqualTo("former player " + id);
        assertThat(former.getEmail()).isEqualTo("former-player-" + id + "@anonymized.invalid");
        assertThat(jdbc.queryForObject("SELECT user_id FROM empire WHERE player_number = 1", Long.class))
                .as("the empire stays").isEqualTo(id);
        assertThat(mailer.last().to()).as("sent to the address it had").isEqualTo("alpha@example.org");
        assertThat(mailer.last().body()).contains("former player");
        verify(sessions).endSessionsOf("Alpha");
        assertThat(lastNotification()).isEqualTo("Account Alpha anonymized.");

        // where a username was shown
        assertThat(setup.overview(gameNumber).orElseThrow().empires().getFirst().username()).isEqualTo("former player");
        assertThat(empireService.standings(gameNumber, "Hydra").orElseThrow().get(1).email()).isNull();
        assertThat(row("former player").email()).isNull();

        // never log in again
        AppUserDetailsService login = new AppUserDetailsService(users);
        assertThatThrownBy(() -> login.loadUserByUsername("former player " + id)).isInstanceOf(UsernameNotFoundException.class);
        assertThatThrownBy(() -> login.loadUserByUsername("Alpha")).isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void af5_deleteStaysDisabledUntilTheUsernameMatches() {
        openAccount("Nova");
        click("Delete");
        Button delete = dialogButton("Delete");
        assertThat(delete.isEnabled()).isFalse();
        test($(TextField.class).single()).setValue("nova");
        assertThat(delete.isEnabled()).as("case matters").isFalse();
        test($(TextField.class).single()).setValue("Nova");
        assertThat(delete.isEnabled()).isTrue();

        assertThat(service.delete("boss", user("Nova").getId(), AccountStatus.ACTIVE, "Nvoa", null))
                .isEqualTo(new Result.Rejected("Type the username to confirm."));
        assertThat(users.findByUsernameKey("nova")).isPresent();
    }

    @Test
    void af6_theGameMasterOfARunningGameIsRefused() {
        openAccount("Hydra");
        click("Disable");

        assertThat(dialogText()).contains("Hydra runs game " + gameNumber + ". Assign a new game master first.");
        assertThat($(Dialog.class).single().getElement().getTextRecursively()).contains("Open game " + gameNumber);
        assertThat(service.delete("boss", user("Hydra").getId(), AccountStatus.ACTIVE, "Hydra", null))
                .isEqualTo(new Result.Rejected("Hydra runs game " + gameNumber + ". Assign a new game master first."));
        assertThat(user("Hydra").isEnabled()).isTrue();
        assertThat(mailer.sent()).isEmpty();

        ending.end(gameNumber, "Hydra", GameEndService.Choice.CANCEL, "Server fire");
        assertThat(service.disable("boss", user("Hydra").getId(), AccountStatus.ACTIVE, null))
                .as("an ended game does not block").isInstanceOf(Result.Done.class);
    }

    @Test
    void af7_anAnonymizedAccountIsReadOnly() {
        long id = user("Alpha").getId();
        service.delete("boss", id, AccountStatus.ACTIVE, "Alpha", null);

        navigate(StartView.class);
        UI.getCurrent().navigate(AccountView.class, AccountView.account(id));

        assertThat(text()).contains("former player", "StatusAnonymized", "show it as former player",
                "Game " + gameNumber + ": Dawn");
        assertThat(buttons()).isEmpty();
        assertThat(service.enable("boss", id, AccountStatus.ANONYMIZED)).isInstanceOf(Result.Changed.class);
    }

    @Test
    void af8_noMatchingAccount() {
        navigate(AccountsView.class);
        test($(TextField.class).single()).setValue("zzz");

        assertThat(visibleRows()).isEmpty();
        assertThat(grid().getEmptyStateText()).isEqualTo("No account matches.");
    }

    @Test
    void af9_theAccountChangedMeanwhile() {
        openAccount("Pending");
        jdbc.update("UPDATE app_user SET enabled = TRUE, email_confirmed_at = CURRENT_TIMESTAMP WHERE username = 'Pending'");

        click("Confirm email");
        clickInDialog("Confirm email");

        assertThat(lastNotification()).isEqualTo("This account has changed. Check it again.");
        assertThat(text()).contains("StatusActive");
        assertThat(buttons()).containsExactly("Disable", "Delete");
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af10_theEmailCannotBeSent() {
        mailer.setFailing(true);

        assertThat(service.disable("boss", user("Nova").getId(), AccountStatus.ACTIVE, null))
                .isEqualTo(new Result.Done("Account Nova disabled. The email to the user could not be sent.", false));
        assertThat(user("Nova").isEnabled()).isFalse();
    }

    @Test
    void af11_databaseError() {
        doThrow(new DataAccessResourceFailureException("down")).when(games).findByGameMasterOrderByGameNumber(any());

        assertThat(service.disable("boss", user("Nova").getId(), AccountStatus.ACTIVE, null))
                .isEqualTo(new Result.Rejected("Failed to save. Please try again."));
        reset(games);
        assertThat(user("Nova").isEnabled()).isTrue();
        assertThat(mailer.sent()).isEmpty();
        verify(sessions, never()).endSessionsOf(any());
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Nova", roles = "USER")
    void br01_onlyTheAdmin() {
        navigate(StartView.class);
        assertThat($(Button.class).withText("Accounts").exists()).isFalse();
        UI.getCurrent().navigate("admin/accounts");
        assertThat(getCurrentView()).isNotInstanceOf(AccountsView.class);
        assertThat(service.disable("Nova", user("Bravo").getId(), AccountStatus.ACTIVE, null))
                .isEqualTo(new Result.Rejected("Only the admin can manage accounts."));
    }

    @Test
    @WithAnonymousUser
    void br01_visitorsAreSentToLogin() {
        navigate("admin/accounts", LoginView.class);
    }

    @Test
    void br01_theAdminsOwnAccountIsNotShown() {
        assertThat(service.details(user("boss").getId())).isEmpty();
        assertThat(service.disable("boss", user("boss").getId(), AccountStatus.ACTIVE, null)).isInstanceOf(Result.Changed.class);
    }

    @Test
    void br04_setUpSkipsDisabledAccountsWhoKeepTheirPlace() {
        waitingList.join("Nova", WaitingListType.NEW_GAME, List.of(1));
        int second = ((CreateGameResult.Created) gameCreation.createGame("Dusk", user("Hydra").getId())).gameNumber();
        assertThat(setup.candidates(second)).extracting(SetupCandidate::username).containsExactly("Nova");

        service.disable("boss", user("Nova").getId(), AccountStatus.ACTIVE, null);
        assertThat(setup.candidates(second)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM waiting_list_entry WHERE user_id = ?", String.class,
                user("Nova").getId())).isEqualTo("WAITING");

        service.enable("boss", user("Nova").getId(), AccountStatus.DISABLED);
        assertThat(setup.candidates(second)).extracting(SetupCandidate::username).containsExactly("Nova");
    }

    @Test
    void br08_theAddressAndUsernameAreFreeAgain() {
        service.delete("boss", user("Alpha").getId(), AccountStatus.ACTIVE, "Alpha", null);

        AppUser again = users.save(account("Alpha"));

        assertThat(again.getEmail()).isEqualTo("alpha@example.org");
    }

    @Test
    void br10_theMessageHasAtMost500Characters() {
        assertThat(service.disable("boss", user("Nova").getId(), AccountStatus.ACTIVE, "x".repeat(501)))
                .isEqualTo(new Result.Rejected("At most 500 characters."));
        assertThat(user("Nova").isEnabled()).isTrue();
        openAccount("Nova");
        click("Disable");
        assertThat($(TextArea.class).single().getMaxLength()).isEqualTo(500);
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openAccount(String username) {
        navigate(StartView.class);
        UI.getCurrent().navigate(AccountView.class, AccountView.account(user(username).getId()));
        assertThat(getCurrentView()).isInstanceOf(AccountView.class);
    }

    private AppUser user(String username) {
        return users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow();
    }

    private List<AccountRow> rows() {
        return service.accounts();
    }

    private AccountRow row(String username) {
        return rows().stream().filter(r -> r.username().equals(username)).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private Grid<AccountRow> grid() {
        return $(Grid.class).single();
    }

    private List<AccountRow> visibleRows() {
        return grid().getListDataView().getItems().toList();
    }

    private List<String> buttons() {
        return $(Button.class).all().stream().map(Button::getText)
                .filter(t -> !t.equals("Log out")).toList();
    }

    private void click(String label) {
        test($(Button.class).withText(label).single()).click();
    }

    private Button dialogButton(String label) {
        return $(Dialog.class).single().getFooter().getElement().getChildren()
                .map(e -> e.getComponent().orElseThrow()).filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getText().equals(label)).findFirst().orElseThrow();
    }

    private void clickInDialog(String label) {
        test(dialogButton(label)).click();
    }

    private String dialogText() {
        return $(Dialog.class).single().getElement().getTextRecursively();
    }

    private String lastNotification() {
        return test($(Notification.class).last()).getText();
    }

    private String text() {
        return getCurrentView().getElement().getTextRecursively();
    }

    private AppUser admin(String username) {
        AppUser user = account(username);
        user.setRole(Role.ADMIN);
        return user;
    }

    private AppUser account(String username) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(username.toLowerCase() + "@example.org");
        user.setRole(Role.USER);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode("correct-horse-battery"));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }
}
