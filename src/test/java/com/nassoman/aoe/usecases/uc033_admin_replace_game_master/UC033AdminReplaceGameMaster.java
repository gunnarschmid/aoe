package com.nassoman.aoe.usecases.uc033_admin_replace_game_master;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameEndService;
import com.nassoman.aoe.games.GameEndService.Choice;
import com.nassoman.aoe.games.GameMasterReplacement;
import com.nassoman.aoe.games.GameRole;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.notification.Notification;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

/**
 * UC-033: Admin Replaces the Game Master of a Game (spec/use-cases/use-case-033-admin-replace-game-master.md).
 * <p>
 * Hydra runs the running game "Dawn"; Alpha … Hotel are players 1 … 8. Nova and Orion can take over;
 * "boss" is the admin.
 */
@SpringBootTest
@WithMockUser(username = "boss", roles = "ADMIN")
@ExtendWith(OutputCaptureExtension.class)
class UC033AdminReplaceGameMaster extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired GameMasterReplacement replacement;
    @Autowired GameEndService ending;
    @Autowired RecordingMailer mailer;
    @Autowired TurnEvaluationService evaluation;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean GameRepository games;

    int gameNumber;
    AppUser nova;

    @BeforeEach
    void setUp() {
        cleanUp();
        users.save(admin("boss"));
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        nova = users.save(account("Nova"));
        users.save(account("Orion"));
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
        mailer.reset();
        mailer.setFailing(false);
    }

    @AfterEach
    void cleanUp() {
        reset(games);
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
    void mainFlow_theAdminHandsTheGameToAnotherGameMaster(CapturedOutput output) {
        openGamePage();
        test($(Button.class).withText("Replace game master").single()).click();

        Dialog dialog = $(Dialog.class).single(); // 1.
        assertThat(dialog.getHeaderTitle()).isEqualTo("Replace game master");
        assertThat(dialog.getElement().getTextRecursively()).contains("Game " + gameNumber + " is run by Hydra.");
        assertThat(candidateLabels()).containsExactly("Nova (nova@example.org)", "Orion (orion@example.org)");

        choose("Nova"); // 2.
        test($(Button.class).withText("Replace").single()).click();

        assertThat(gameMaster()).isEqualTo("Nova"); // 3.
        assertThat(mailer.sent()).hasSize(2);
        RecordingMailer.Mail toNew = mailer.sent().getFirst(); // 4.
        assertThat(toNew.to()).isEqualTo("nova@example.org");
        assertThat(toNew.subject()).isEqualTo("You are game master of game " + gameNumber + ": Dawn");
        assertThat(toNew.body()).contains("/games/" + gameNumber + "/admin");
        RecordingMailer.Mail toOld = mailer.sent().get(1); // 5.
        assertThat(toOld.to()).isEqualTo("hydra@example.org");
        assertThat(toOld.subject()).isEqualTo("You no longer run game " + gameNumber + ": Dawn");

        assertThat($(Dialog.class).exists()).isFalse(); // 6.
        assertThat(lastNotification()).isEqualTo("Nova is now game master of game " + gameNumber + ".");
        assertThat(text()).contains("Game masterNova");
        assertThat(output).contains("Admin boss replaced the game master of game " + gameNumber + ": Hydra -> Nova"); // BR-06
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_noUserCanTakeOver() {
        jdbc.update("UPDATE app_user SET enabled = FALSE WHERE username IN ('Nova', 'Orion')");
        openGamePage();
        test($(Button.class).withText("Replace game master").single()).click();

        assertThat($(Dialog.class).single().getElement().getTextRecursively())
                .contains("No user can take over this game. A game master needs an active account with a confirmed "
                        + "email address and no seat in this game.");
        assertThat($(ComboBox.class).exists()).as("the hidden field").isFalse();
        assertThat($(Button.class).withText("Replace").single().isEnabled()).isFalse();
    }

    @Test
    void af2_theChosenUserIsNoLongerEligible() {
        openGamePage();
        test($(Button.class).withText("Replace game master").single()).click();
        choose("Nova");
        jdbc.update("UPDATE app_user SET enabled = FALSE WHERE username = 'Nova'");

        test($(Button.class).withText("Replace").single()).click();

        assertThat(gameMaster()).isEqualTo("Hydra");
        ComboBox<Object> field = field();
        assertThat(field.isInvalid()).isTrue();
        assertThat(field.getErrorMessage()).isEqualTo("This user can no longer take over. Choose another one.");
        assertThat(candidateLabels()).containsExactly("Orion (orion@example.org)");
        assertThat(field.getValue()).isNull();
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af3_theGameEndedMeanwhile() {
        openGamePage();
        test($(Button.class).withText("Replace game master").single()).click();
        choose("Nova");
        assertThat(ending.end(gameNumber, "Hydra", Choice.CANCEL, "Server fire")).isInstanceOf(GameEndService.Result.Done.class);
        mailer.reset();

        test($(Button.class).withText("Replace").single()).click();

        assertThat(gameMaster()).isEqualTo("Hydra");
        assertThat(lastNotification()).isEqualTo("This game has ended.");
        assertThat(mailer.sent()).isEmpty();
        assertThat($(Button.class).withText("Replace game master").exists()).as("BR-01").isFalse();
    }

    @Test
    void af4_anEmailCannotBeSent() {
        mailer.setFailing(true);

        GameMasterReplacement.Result result = replacement.replace(gameNumber, "boss", nova.getId());

        assertThat(result).isEqualTo(new GameMasterReplacement.Result.Done(
                "Nova is now game master of game " + gameNumber + ". An email could not be sent."));
        assertThat(gameMaster()).isEqualTo("Nova");
    }

    @Test
    void af5_theAdminCancels() {
        openGamePage();
        test($(Button.class).withText("Replace game master").single()).click();
        choose("Nova");
        test($(Button.class).withText("Cancel").single()).click();

        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(gameMaster()).isEqualTo("Hydra");
        assertThat(mailer.sent()).isEmpty();
    }

    @Test
    void af6_databaseError() {
        doThrow(new DataAccessResourceFailureException("down")).when(games).save(any(Game.class));

        assertThat(replacement.replace(gameNumber, "boss", nova.getId()))
                .isEqualTo(new GameMasterReplacement.Result.Rejected("Failed to save. Please try again."));

        reset(games);
        assertThat(gameMaster()).isEqualTo("Hydra");
        assertThat(mailer.sent()).isEmpty();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void br01_theGameMasterCannotReplaceThemself() {
        openGamePage();
        assertThat($(Button.class).withText("Replace game master").exists()).isFalse();
        assertThat(replacement.replace(gameNumber, "Hydra", nova.getId()))
                .isEqualTo(new GameMasterReplacement.Result.Rejected("Only the admin can replace a game master."));
        assertThat(gameMaster()).isEqualTo("Hydra");
    }

    @Test
    void br01_aGameInSetUpCanBeHandedOn() {
        int second = ((CreateGameResult.Created) gameCreation.createGame("Dusk", users.findByUsernameKey("orion")
                .orElseThrow().getId())).gameNumber();
        assertThat(replacement.canReplace(second)).isTrue();
        assertThat(replacement.replace(second, "boss", nova.getId())).isInstanceOf(GameMasterReplacement.Result.Done.class);
        assertThat(gameMaster(second)).isEqualTo("Nova");
    }

    @Test
    void br02_whoCanTakeOver() {
        AppUser unconfirmed = account("Pending");
        unconfirmed.setEmailConfirmedAt(null);
        unconfirmed.setEnabled(false);
        users.save(unconfirmed);
        users.save(admin("Root"));
        waitingList.join("Orion", WaitingListType.NEW_GAME, List.of(1)); // on a waiting list: still eligible

        assertThat(replacement.candidates(gameNumber)).extracting(c -> c.username())
                .as("not Hydra (current), the players (seats), Pending (unconfirmed) or the admins")
                .containsExactly("Nova", "Orion");
        long alpha = users.findByUsernameKey("alpha").orElseThrow().getId();
        assertThat(replacement.replace(gameNumber, "boss", alpha))
                .isEqualTo(new GameMasterReplacement.Result.Rejected("This user can no longer take over. Choose another one."));
    }

    @Test
    void br03_theRightsMoveAtOnce() {
        assertThat(setup.role(gameNumber, "Hydra", false)).contains(GameRole.GAME_MASTER);

        replacement.replace(gameNumber, "boss", nova.getId());

        assertThat(setup.role(gameNumber, "Nova", false)).contains(GameRole.GAME_MASTER);
        assertThat(setup.role(gameNumber, "Hydra", false)).isEmpty();
        assertThat(ending.check(gameNumber, "Hydra")).contains("You do not have permission to end this game.");
        assertThat(ending.check(gameNumber, "Nova")).isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM game WHERE game_number = ?", String.class, gameNumber))
                .isEqualTo("ACTIVE");
    }

    @Test
    void br04_br05_playersAreNotToldAndTheOldGameMasterIsNotToldWhoTookOver() {
        int news = jdbc.queryForObject("SELECT COUNT(*) FROM news_item", Integer.class);

        replacement.replace(gameNumber, "boss", nova.getId());

        assertThat(mailer.sent()).extracting(RecordingMailer.Mail::to).containsExactly("nova@example.org", "hydra@example.org");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM news_item", Integer.class)).isEqualTo(news);
        assertThat(mailer.sent().get(1).body()).doesNotContain("Nova");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
    }

    private String gameMaster() {
        return gameMaster(gameNumber);
    }

    private String gameMaster(int number) {
        return jdbc.queryForObject("SELECT u.username FROM game g JOIN app_user u ON u.id = g.game_master_user_id "
                + "WHERE g.game_number = ?", String.class, number);
    }

    @SuppressWarnings("unchecked")
    private ComboBox<Object> field() {
        return $(ComboBox.class).withLabel("New game master").single();
    }

    private List<String> candidateLabels() {
        ComboBox<Object> field = field();
        return field.getListDataView().getItems().map(item -> field.getItemLabelGenerator().apply(item)).toList();
    }

    private void choose(String username) {
        ComboBox<Object> field = field();
        field.setValue(field.getListDataView().getItems()
                .filter(item -> field.getItemLabelGenerator().apply(item).startsWith(username + " ("))
                .findFirst().orElseThrow());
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
