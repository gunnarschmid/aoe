package com.nassoman.aoe.usecases.uc031_admin_create_game;

import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSummary;
import com.nassoman.aoe.games.GamesView;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.security.LoginView;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-031: Admin Creates a Game (spec/use-cases/use-case-031-admin-create-game.md).
 */
@SpringBootTest
@WithMockUser(username = "boss", roles = "ADMIN")
class UC031AdminCreateGame extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    @Autowired RecordingMailer mailer;
    @Autowired GameRepository games;
    @Autowired AppUserRepository users;
    @Autowired EmailConfirmationRepository confirmations;
    @Autowired PasswordResetRepository resets;
    @Autowired GameCreationService service;
    @Autowired PasswordEncoder passwordEncoder;

    AppUser sunfire;

    @BeforeEach
    void setUp() {
        games.deleteAll();
        resets.deleteAll();
        confirmations.deleteAll();
        users.deleteAll();
        mailer.reset();
        users.save(account("boss", "boss@example.org", Role.ADMIN, true, true));
        sunfire = users.save(account("Sunfire", "sunfire@example.org", Role.USER, true, true));
    }

    /** Games reference their game master, so other use cases' tests could not delete users. */
    @AfterEach
    void removeGames() {
        games.deleteAll();
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_createGameWithGameMaster() {
        users.save(account("Aurora", "aurora@example.org", Role.USER, true, true));
        navigate(GamesView.class);

        // 1.–2. Dialog with name and the eligible users
        test($(Button.class).withText("Create game").single()).click();
        assertThat($(Dialog.class).single().isOpened()).isTrue();
        assertThat(candidateLabels()).containsExactly("Aurora (aurora@example.org)", "Sunfire (sunfire@example.org)");

        // 3.–4.
        test($(TextField.class).withLabel("Name").single()).setValue("Rising Ashes");
        chooseGameMaster("Sunfire");
        test($(Button.class).withText("Create").single()).click();

        // 5. The game
        Game game = games.findByGameNumber(1).orElseThrow();
        assertThat(game.getName()).isEqualTo("Rising Ashes");
        assertThat(game.getStatus()).isEqualTo(GameStatus.SETUP);
        assertThat(game.getGameMaster().getId()).isEqualTo(sunfire.getId());
        assertThat(game.getCreatedAt()).isNotNull();
        assertThat(game.getCurrentTurnNumber()).isZero();

        // 6. The email
        RecordingMailer.Mail mail = mailer.last();
        assertThat(mail.to()).isEqualTo("sunfire@example.org");
        assertThat(mail.subject()).isEqualTo("You are game master of game 1: Rising Ashes");
        assertThat(mail.body()).contains("http://localhost:8080/games/1/admin");

        // 7. Dialog closed, list and notification
        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(rows()).containsExactly(new GameSummary(1, "Rising Ashes", GameStatus.SETUP, "Sunfire"));
        assertThat(test($(Notification.class).last()).getText()).isEqualTo("Game 1 created");
    }

    @Test
    void mainFlow_gamesListNewestFirst() {
        service.createGame("First", sunfire.getId());
        service.createGame("Second", sunfire.getId());

        navigate(GamesView.class);

        assertThat(rows()).extracting(GameSummary::gameNumber).containsExactly(2, 1);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_noEligibleUser() {
        users.delete(sunfire);
        users.save(account("Newbie", "newbie@example.org", Role.USER, false, false));
        users.save(account("Benched", "benched@example.org", Role.USER, false, true));
        navigate(GamesView.class);

        test($(Button.class).withText("Create game").single()).click();

        assertThat($(Paragraph.class).withText(
                "No user can be game master yet. A game master needs an active account with a confirmed email address.")
                .exists()).isTrue();
        assertThat($(Button.class).withText("Create").single().isEnabled()).isFalse();
        assertThat($(ComboBox.class).withLabel("Game master").exists()).isFalse();
    }

    @Test
    void af2_nameTooLong() {
        navigate(GamesView.class);
        test($(Button.class).withText("Create game").single()).click();

        test($(TextField.class).withLabel("Name").single()).setValue("x".repeat(41));
        chooseGameMaster("Sunfire");
        test($(Button.class).withText("Create").single()).click();

        TextField name = $(TextField.class).withLabel("Name").single();
        assertThat(name.isInvalid()).isTrue();
        assertThat(name.getErrorMessage()).isEqualTo("At most 40 characters");
        assertThat(games.count()).isZero();
        assertThat($(Dialog.class).single().isOpened()).isTrue();
    }

    @Test
    void af3_userNoLongerEligible() {
        users.save(account("Aurora", "aurora@example.org", Role.USER, true, true));
        navigate(GamesView.class);
        test($(Button.class).withText("Create game").single()).click();
        chooseGameMaster("Sunfire");

        // Disabled by the admin in another tab while the dialog is open.
        sunfire.setEnabled(false);
        users.save(sunfire);
        test($(Button.class).withText("Create").single()).click();

        ComboBox<?> gameMaster = $(ComboBox.class).withLabel("Game master").single();
        assertThat(gameMaster.isInvalid()).isTrue();
        assertThat(gameMaster.getErrorMessage()).isEqualTo("This user can no longer be game master. Choose another one.");
        assertThat(gameMaster.getValue()).isNull();
        assertThat(candidateLabels()).containsExactly("Aurora (aurora@example.org)");
        assertThat(games.count()).isZero();
        assertThat(mailer.sent()).isEmpty();

        // Back to step 3
        chooseGameMaster("Aurora");
        test($(Button.class).withText("Create").single()).click();
        assertThat(games.findByGameNumber(1)).isPresent();
    }

    @Test
    void af4_emailCannotBeSent() {
        mailer.setFailing(true);
        navigate(GamesView.class);
        test($(Button.class).withText("Create game").single()).click();
        chooseGameMaster("Sunfire");

        test($(Button.class).withText("Create").single()).click();

        assertThat(games.findByGameNumber(1)).isPresent();
        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(test($(Notification.class).last()).getText())
                .isEqualTo("Game 1 created. The email to the game master could not be sent.");
    }

    @Test
    void af5_cancel() {
        navigate(GamesView.class);
        test($(Button.class).withText("Create game").single()).click();
        test($(TextField.class).withLabel("Name").single()).setValue("Never");
        chooseGameMaster("Sunfire");

        test($(Button.class).withText("Cancel").single()).click();

        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(games.count()).isZero();
        assertThat(mailer.sent()).isEmpty();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Sunfire", roles = "USER")
    void br01_onlyTheAdminOpensTheGamesPage() {
        navigate(StartView.class);
        assertThat($(Button.class).withText("Games").exists()).as("button for a user").isFalse();

        UI.getCurrent().navigate("admin/games");

        assertThat(getCurrentView()).isNotInstanceOf(GamesView.class);
    }

    @Test
    @WithAnonymousUser
    void br01_visitorsAreSentToLogin() {
        navigate("admin/games", LoginView.class);
    }

    @Test
    void br01_adminReachesGamesFromTheStartPage() {
        navigate(StartView.class);

        test($(Button.class).withText("Games").single()).click();

        assertThat(getCurrentView()).isInstanceOf(GamesView.class);
    }

    @Test
    void br02_whoCanBeGameMaster() {
        users.save(account("Newbie", "newbie@example.org", Role.USER, false, false));   // email not confirmed
        users.save(account("Benched", "benched@example.org", Role.USER, false, true));  // disabled by the admin
        AppUser running = users.save(account("Runner", "runner@example.org", Role.USER, true, true));
        service.createGame("Running", running.getId()); // already runs a game: still eligible

        assertThat(service.candidates()).extracting(c -> c.username()).containsExactly("Runner", "Sunfire");

        AppUser admin = users.findByUsernameKey("boss").orElseThrow();
        assertThat(service.createGame("Admin's", admin.getId())).isInstanceOf(
                com.nassoman.aoe.games.CreateGameResult.Invalid.class);
    }

    @Test
    void br02_gameMasterIsRequired() {
        navigate(GamesView.class);
        test($(Button.class).withText("Create game").single()).click();

        test($(Button.class).withText("Create").single()).click();

        ComboBox<?> gameMaster = $(ComboBox.class).withLabel("Game master").single();
        assertThat(gameMaster.isInvalid()).isTrue();
        assertThat(gameMaster.getErrorMessage()).isEqualTo("Choose a game master.");
        assertThat(games.count()).isZero();
    }

    @Test
    @Transactional
    void br03_oneUserRunsSeveralGames() {
        service.createGame("One", sunfire.getId());
        service.createGame("Two", sunfire.getId());

        assertThat(games.findByGameMasterOrderByGameNumber(sunfire)).extracting(Game::getName)
                .containsExactly("One", "Two");
    }

    @Test
    void br04_numbersSequentialAndFailedAttemptsUseNone() {
        service.createGame("One", sunfire.getId());
        service.createGame("x".repeat(41), sunfire.getId());              // AF-2
        service.createGame("Nobody", Long.MAX_VALUE);                    // AF-3
        service.createGame("Two", sunfire.getId());

        assertThat(games.findAll()).extracting(Game::getGameNumber).containsExactlyInAnyOrder(1, 2);
        assertThat(games.findByGameNumber(2).orElseThrow().getName()).isEqualTo("Two");
    }

    @Test
    void br05_nameOptionalTrimmedNotUnique() {
        service.createGame("   ", sunfire.getId());
        service.createGame("  " + "y".repeat(40) + "  ", sunfire.getId());
        service.createGame("Same", sunfire.getId());
        service.createGame("Same", sunfire.getId());

        assertThat(games.findAll()).extracting(Game::getGameNumber, Game::getName).containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple(1, "Game 1"),
                org.assertj.core.groups.Tuple.tuple(2, "y".repeat(40)),
                org.assertj.core.groups.Tuple.tuple(3, "Same"),
                org.assertj.core.groups.Tuple.tuple(4, "Same"));
    }

    @Test
    void br05_dialogShowsTheDefaultName() {
        service.createGame("First", sunfire.getId());
        navigate(GamesView.class);

        test($(Button.class).withText("Create game").single()).click();

        assertThat($(TextField.class).withLabel("Name").single().getPlaceholder()).isEqualTo("Game 2");
    }

    @Test
    void br06_emailNamesTheGameAndLinksOnly() {
        users.save(account("Aurora", "aurora@example.org", Role.USER, true, true));

        service.createGame("", sunfire.getId());

        assertThat(mailer.sent()).singleElement().satisfies(mail -> {
            assertThat(mail.to()).isEqualTo("sunfire@example.org");
            assertThat(mail.subject()).isEqualTo("You are game master of game 1: Game 1");
            assertThat(mail.body()).contains("game 1", "\"Game 1\"", "http://localhost:8080/games/1/admin")
                    .doesNotContain("aurora", "boss");
        });
    }

    // --- Helpers ----------------------------------------------------------------------------

    private AppUser account(String username, String email, Role role, boolean enabled, boolean confirmed) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setRole(role);
        user.setEnabled(enabled);
        user.setPasswordHash(passwordEncoder.encode("correct-horse-battery"));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(confirmed ? Instant.now() : null);
        return user;
    }

    @SuppressWarnings("unchecked")
    private ComboBox<Object> gameMasterField() {
        return $(ComboBox.class).withLabel("Game master").single();
    }

    private List<String> candidateLabels() {
        ComboBox<Object> field = gameMasterField();
        return field.getListDataView().getItems().map(item -> field.getItemLabelGenerator().apply(item)).toList();
    }

    private void chooseGameMaster(String username) {
        ComboBox<Object> field = gameMasterField();
        Object candidate = field.getListDataView().getItems()
                .filter(item -> field.getItemLabelGenerator().apply(item).startsWith(username + " ("))
                .findFirst().orElseThrow();
        field.setValue(candidate);
    }

    @SuppressWarnings("unchecked")
    private List<GameSummary> rows() {
        Grid<GameSummary> grid = $(Grid.class).single();
        return grid.getListDataView().getItems().toList();
    }
}
