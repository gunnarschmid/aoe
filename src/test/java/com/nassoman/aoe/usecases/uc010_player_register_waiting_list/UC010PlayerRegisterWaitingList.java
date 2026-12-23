package com.nassoman.aoe.usecases.uc010_player_register_waiting_list;

import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.HomePlanetPreference;
import com.nassoman.aoe.model.waitinglist.WaitingListEntry;
import com.nassoman.aoe.model.waitinglist.WaitingListStatus;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.repository.user.EmailConfirmationRepository;
import com.nassoman.aoe.repository.user.PasswordResetRepository;
import com.nassoman.aoe.repository.waitinglist.WaitingListEntryRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.GameWishes;
import com.nassoman.aoe.waitinglist.HomePlanet;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.nassoman.aoe.waitinglist.WaitingListView;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberFieldTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * UC-010: Player Registers for a Game (spec/use-cases/use-case-010-player-register-waiting-list.md).
 */
@SpringBootTest
@WithMockUser(username = "Sunfire", roles = "USER")
class UC010PlayerRegisterWaitingList extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    @Autowired WaitingListService service;
    @Autowired WaitingListEntryRepository entries;
    @Autowired GameRepository games;
    @Autowired GameCreationService gameCreation;
    @Autowired AppUserRepository users;
    @Autowired EmailConfirmationRepository confirmations;
    @Autowired PasswordResetRepository resets;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired PlatformTransactionManager transactionManager;

    List<HomePlanet> planets;

    @BeforeEach
    void setUp() {
        cleanUp();
        users.save(account("boss", Role.ADMIN));
        users.save(account("Sunfire", Role.USER));
        planets = service.homePlanets();
    }

    /** Entries and games reference users, so other use cases' tests could not delete users. */
    @AfterEach
    void cleanUp() {
        entries.deleteAll();
        games.deleteAll();
        resets.deleteAll();
        confirmations.deleteAll();
        users.deleteAll();
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_joinTheNewGameListWithPreferences() {
        // 1. Both lists, nobody waiting
        navigate(WaitingListView.class);
        assertThat(paragraphs()).contains("0 players are waiting.");

        // 2.–3. The eight home planets, none ranked
        test(joinButton("a new game")).click();
        assertThat($(Dialog.class).single().getHeaderTitle()).isEqualTo("Join the list for a new game");
        assertThat(planets).hasSize(8).extracting(HomePlanet::number).containsExactly(1, 2, 3, 4, 5, 6, 7, 8);
        assertThat(checkbox(1).getValue()).isFalse();

        // 4. Rank planet 3 first, then 1
        test(checkbox(3)).check();
        test(checkbox(1)).check();

        // 5.–6.
        test($(Button.class).withText("Join the list").single()).click();
        WaitingListEntry entry = onlyEntry();
        assertThat(entry.getListType()).isEqualTo(WaitingListType.NEW_GAME);
        assertThat(entry.getStatus()).isEqualTo(WaitingListStatus.WAITING);
        assertThat(preferencesOf(entry)).containsExactly(3, 1);

        // 7. The entry with position and preferences
        assertThat($(Dialog.class).exists()).isFalse();
        assertThat(paragraphs()).contains("You are number 1 of 1.",
                "Your preferences: " + label(3) + ", " + label(1) + ".");
        assertThat($(Button.class).withText("Change preferences").exists()).isTrue();
        assertThat($(Button.class).withText("Withdraw").exists()).isTrue();
    }

    @Test
    void mainFlow_startPageLeadsToTheWaitingList() {
        navigate(StartView.class);

        test($(Button.class).withText("Join a game").single()).click();

        assertThat(getCurrentView()).isInstanceOf(WaitingListView.class);
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_fewerThanEightPreferences() {
        navigate(WaitingListView.class);
        test(joinButton("a new game")).click();
        assertThat(hintShown()).isTrue();

        planets.forEach(planet -> test(checkbox(planet.number())).check());
        assertThat(hintShown()).as("all eight ranked").isFalse();
        test(checkbox(5)).uncheck();
        assertThat(hintShown()).isTrue();

        planets.forEach(planet -> {
            if (checkbox(planet.number()).getValue()) {
                test(checkbox(planet.number())).uncheck();
            }
        });
        test($(Button.class).withText("Join the list").single()).click();

        assertThat(preferencesOf(onlyEntry())).isEmpty();
        assertThat(paragraphs()).contains("No preferences: your home planet is assigned by lot.");
    }

    @Test
    void af2_joinTheStandbyList() {
        navigate(WaitingListView.class);

        test(joinButton("stand-by")).click();
        ConfirmDialog confirm = $(ConfirmDialog.class).single();
        assertThat(test(confirm).getText()).isEqualTo(
                "As a stand-by player you take over a free seat in a running game. You cannot choose the game or the seat.");
        test(confirm).confirm();

        WaitingListEntry entry = onlyEntry();
        assertThat(entry.getListType()).isEqualTo(WaitingListType.STANDBY);
        assertThat(preferencesOf(entry)).isEmpty();
        assertThat(paragraphs()).contains("You are number 1 of 1.");
        assertThat($(Button.class).withText("Change preferences").exists()).as("stand-by has no preferences").isFalse();
    }

    @Test
    void af2_cancelStandby() {
        navigate(WaitingListView.class);
        test(joinButton("stand-by")).click();

        test($(ConfirmDialog.class).single()).cancel();

        assertThat(entries.count()).isZero();
    }

    @Test
    void af3_alreadyWaiting_entryShownInsteadOfJoin() {
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of(2));

        navigate(WaitingListView.class);

        assertThat(paragraphs()).contains("You are number 1 of 1.", "Your preferences: " + label(2) + ".");
        assertThat(joinButtons()).extracting(b -> b.getAriaLabel().orElse("")).containsExactly("Join the list for stand-by");
    }

    @Test
    void af4_changePreferencesKeepsThePlace() {
        users.save(account("Aurora", Role.USER));
        users.save(account("Comet", Role.USER));
        service.join("Aurora", WaitingListType.NEW_GAME, List.of());
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of(1, 2));
        service.join("Comet", WaitingListType.NEW_GAME, List.of());
        int positionBefore = entryOf("Sunfire", WaitingListType.NEW_GAME).getListPosition();
        navigate(WaitingListView.class);

        test($(Button.class).withText("Change preferences").single()).click();
        assertThat(checkbox(1).getValue()).isTrue();
        assertThat(checkbox(2).getValue()).isTrue();
        // Same planets, other order: replacing must not clash with the old rows.
        test(moveUp(2)).click();
        test(checkbox(4)).check();
        test($(Button.class).withText("Save").single()).click();

        WaitingListEntry entry = entryOf("Sunfire", WaitingListType.NEW_GAME);
        assertThat(preferencesOf(entry)).containsExactly(2, 1, 4);
        assertThat(entry.getListPosition()).isEqualTo(positionBefore);
        assertThat(paragraphs()).contains("You are number 2 of 3.");
    }

    @Test
    void af5_withdraw() {
        users.save(account("Aurora", Role.USER));
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of());
        service.join("Aurora", WaitingListType.NEW_GAME, List.of());
        navigate(WaitingListView.class);

        test($(Button.class).withText("Withdraw").single()).click();
        test($(ConfirmDialog.class).single()).confirm();

        assertThat(entryOfAnyStatus("Sunfire").getStatus()).isEqualTo(WaitingListStatus.WITHDRAWN);
        assertThat(service.overview("Aurora").own(WaitingListType.NEW_GAME).orElseThrow().position()).isEqualTo(1);
        assertThat(joinButtons()).hasSize(2);
        assertThat(paragraphs()).contains("1 player is waiting.");
    }

    @Test
    void af5_withdrawCancelled() {
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of());
        navigate(WaitingListView.class);

        test($(Button.class).withText("Withdraw").single()).click();
        test($(ConfirmDialog.class).single()).cancel();

        assertThat(onlyEntry().getStatus()).isEqualTo(WaitingListStatus.WAITING);
    }

    @Test
    @WithMockUser(username = "boss", roles = "ADMIN")
    void af6_adminIsSentToTheStartPage() {
        navigate("waiting-list", StartView.class);

        assertThat($(Button.class).withText("Join a game").exists()).isFalse();
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void mainFlow_step4a_joinWithGameWishes() {
        navigate(WaitingListView.class);
        test(joinButton("a new game")).click();
        assertThat(earlyEvaluation().getValue()).as("default").hasToString("NONE");
        assertThat(earlyEvaluation().getHelperText()).isEqualTo("If all players have sent their orders, the turn is evaluated one hour after the last change instead of waiting for the deadline.");

        new NumberFieldTester<>(days()).setValue(7);
        test(earlyEvaluation()).selectItem("Yes");
        test($(Button.class).withText("Join the list").single()).click();

        WaitingListEntry entry = onlyEntry();
        assertThat(entry.getTurnIntervalWish()).isEqualTo(7);
        assertThat(entry.getEarlyEvaluationWish()).isTrue();
        assertThat(paragraphs()).as("step 7").contains("Wishes: 7 days between turns · early evaluation: yes.");
        assertThat(service.overview("Sunfire").own(WaitingListType.NEW_GAME).orElseThrow().wishes())
                .isEqualTo(new GameWishes(7, true));
    }

    @Test
    void mainFlow_step4a_wishesAreOptional() {
        navigate(WaitingListView.class);
        test(joinButton("a new game")).click();
        assertThat(days().getValue()).isNull();
        assertThat(days().getPlaceholder()).isEqualTo("No preference");

        test($(Button.class).withText("Join the list").single()).click();

        WaitingListEntry entry = onlyEntry();
        assertThat(entry.getTurnIntervalWish()).isNull();
        assertThat(entry.getEarlyEvaluationWish()).isNull();
        assertThat(paragraphs()).noneMatch(text -> text.startsWith("Wishes:"));
    }

    @Test
    void af4_changeGameWishesKeepsThePlace() {
        users.save(account("Aurora", Role.USER));
        service.join("Aurora", WaitingListType.NEW_GAME, List.of());
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of(1), new GameWishes(10, false));
        navigate(WaitingListView.class);
        assertThat(paragraphs()).contains("Wishes: 10 days between turns · early evaluation: no.");

        test($(Button.class).withText("Change preferences").single()).click();
        assertThat(days().getValue()).isEqualTo(10);
        assertThat(earlyEvaluation().getValue()).hasToString("NO");
        new NumberFieldTester<>(days()).setValue(14);
        test(earlyEvaluation()).selectItem("No preference");
        test($(Button.class).withText("Save").single()).click();

        WaitingListEntry entry = entryOf("Sunfire", WaitingListType.NEW_GAME);
        assertThat(entry.getTurnIntervalWish()).isEqualTo(14);
        assertThat(entry.getEarlyEvaluationWish()).isNull();
        assertThat(preferencesOf(entry)).containsExactly(1);
        assertThat(paragraphs()).contains("You are number 2 of 2.", "Wishes: 14 days between turns.");
    }

    @Test
    void af4_changingOnlyPlanetsKeepsTheWishes() {
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of(1), new GameWishes(5, true));

        service.changePreferences("Sunfire", List.of(2));

        assertThat(onlyEntry().getTurnIntervalWish()).isEqualTo(5);
        assertThat(onlyEntry().getEarlyEvaluationWish()).isTrue();
    }

    @Test
    void br08_daysBetweenTurnsFrom1To28() {
        navigate(WaitingListView.class);
        test(joinButton("a new game")).click();

        new NumberFieldTester<>(days()).setValue(29);
        test($(Button.class).withText("Join the list").single()).click();

        assertThat($(Dialog.class).exists()).as("stays open").isTrue();
        assertThat(days().isInvalid()).isTrue();
        assertThat(days().getErrorMessage()).isEqualTo("Must be 1 to 28 days.");
        assertThat(entries.count()).isZero();

        new NumberFieldTester<>(days()).setValue(1);
        test($(Button.class).withText("Join the list").single()).click();
        assertThat(onlyEntry().getTurnIntervalWish()).isEqualTo(1);
        assertThat(paragraphs()).contains("Wishes: 1 day between turns.");

        assertThatThrownBy(() -> new GameWishes(0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new GameWishes(29, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void br08_standbyHasNoGameWishes() {
        service.join("Sunfire", WaitingListType.STANDBY, List.of(), new GameWishes(7, true));

        WaitingListEntry entry = onlyEntry();
        assertThat(entry.getTurnIntervalWish()).isNull();
        assertThat(entry.getEarlyEvaluationWish()).isNull();
        assertThat(service.overview("Sunfire").own(WaitingListType.STANDBY).orElseThrow().wishes().isEmpty()).isTrue();
    }

    @Test
    void br09_otherPlayersDoNotSeeTheWishes() {
        users.save(account("Aurora", Role.USER));
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of(), new GameWishes(7, true));

        assertThat(service.overview("Aurora").own(WaitingListType.NEW_GAME)).isEmpty();
        assertThat(service.overview("Aurora").waiting(WaitingListType.NEW_GAME)).isEqualTo(1);
    }

    @Test
    void br01_rankingOrderWithArrows() {
        navigate(WaitingListView.class);
        test(joinButton("a new game")).click();
        test(checkbox(1)).check();
        test(checkbox(2)).check();
        test(checkbox(3)).check();
        assertThat(moveUp(1).isEnabled()).as("first cannot move up").isFalse();
        assertThat(moveDown(3).isEnabled()).as("last cannot move down").isFalse();

        test(moveDown(1)).click();   // 2, 1, 3
        test(moveUp(3)).click();     // 2, 3, 1
        test($(Button.class).withText("Join the list").single()).click();

        assertThat(preferencesOf(onlyEntry())).containsExactly(2, 3, 1);
    }

    @Test
    void br01_onlyDistinctHomePlanets() {
        assertThatThrownBy(() -> service.join("Sunfire", WaitingListType.NEW_GAME, List.of(1, 1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.join("Sunfire", WaitingListType.NEW_GAME, List.of(9)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(entries.count()).isZero();
    }

    @Test
    void br02_standbyHasNoPreferences() {
        assertThat(service.join("Sunfire", WaitingListType.STANDBY, List.of(1, 2))).isTrue();

        assertThat(preferencesOf(onlyEntry())).isEmpty();
    }

    @Test
    void br03_oneEntryPerListButBothListsAllowed() {
        assertThat(service.join("Sunfire", WaitingListType.NEW_GAME, List.of())).isTrue();
        assertThat(service.join("Sunfire", WaitingListType.NEW_GAME, List.of(1))).as("second on same list").isFalse();
        assertThat(service.join("Sunfire", WaitingListType.STANDBY, List.of())).isTrue();

        navigate(WaitingListView.class);
        assertThat(joinButtons()).isEmpty();
        assertThat($(Button.class).withText("Withdraw").all()).hasSize(2);
    }

    @Test
    void br04_changingPreferencesKeepsListPosition() {
        users.save(account("Aurora", Role.USER));
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of(1));
        service.join("Aurora", WaitingListType.NEW_GAME, List.of());

        service.changePreferences("Sunfire", List.of(8, 7));

        assertThat(service.overview("Sunfire").own(WaitingListType.NEW_GAME).orElseThrow())
                .satisfies(own -> {
                    assertThat(own.position()).isEqualTo(1);
                    assertThat(own.preferences()).containsExactly(8, 7);
                });
    }

    @Test
    void br05_firstComeFirstServed() {
        users.save(account("Aurora", Role.USER));
        users.save(account("Comet", Role.USER));
        service.join("Aurora", WaitingListType.NEW_GAME, List.of());
        service.join("Sunfire", WaitingListType.NEW_GAME, List.of());
        service.join("Comet", WaitingListType.NEW_GAME, List.of());
        assertThat(position("Comet")).isEqualTo(3);

        service.withdraw("Sunfire", WaitingListType.NEW_GAME);
        assertThat(position("Comet")).as("moves up").isEqualTo(2);

        service.join("Sunfire", WaitingListType.NEW_GAME, List.of());
        assertThat(position("Sunfire")).as("joins again at the end").isEqualTo(3);
        assertThat(position("Aurora")).isEqualTo(1);
    }

    @Test
    void br06_adminNeverJoinsButGameMastersCan() {
        assertThat(service.join("boss", WaitingListType.NEW_GAME, List.of())).isFalse();
        assertThat(service.join("boss", WaitingListType.STANDBY, List.of())).isFalse();

        AppUser sunfire = users.findByUsernameKey("sunfire").orElseThrow();
        gameCreation.createGame("Run by Sunfire", sunfire.getId());
        assertThat(service.join("Sunfire", WaitingListType.NEW_GAME, List.of())).isTrue();
    }

    @Test
    void br07_onlyCountsOfOtherUsers() {
        users.save(account("Aurora", Role.USER));
        service.join("Aurora", WaitingListType.NEW_GAME, List.of(1, 2, 3));

        navigate(WaitingListView.class);

        assertThat(paragraphs()).contains("1 player is waiting.");
        assertThat(String.join(" ", paragraphs())).doesNotContain("Aurora");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private AppUser account(String username, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setEmail(username.toLowerCase() + "@example.org");
        user.setRole(role);
        user.setEnabled(true);
        user.setPasswordHash(passwordEncoder.encode("correct-horse-battery"));
        user.setCreatedAt(Instant.now());
        user.setEmailConfirmedAt(Instant.now());
        return user;
    }

    private IntegerField days() {
        return $(IntegerField.class).withCaption("Time between turns").single();
    }

    @SuppressWarnings("unchecked")
    private RadioButtonGroup<Object> earlyEvaluation() {
        return (RadioButtonGroup<Object>) $(RadioButtonGroup.class).withCaption("Early evaluation").single();
    }

    private Button joinButton(String list) {
        return $(Button.class).withCondition(b -> b.getAriaLabel().orElse("").equals("Join the list for " + list)).single();
    }

    private List<Button> joinButtons() {
        return $(Button.class).withCondition(b -> b.getAriaLabel().orElse("").startsWith("Join the list for ")).all();
    }

    private Checkbox checkbox(int planet) {
        return $(Checkbox.class).withLabel(label(planet)).single();
    }

    private Button moveUp(int planet) {
        return arrow("Move " + name(planet) + " up");
    }

    private Button moveDown(int planet) {
        return arrow("Move " + name(planet) + " down");
    }

    private Button arrow(String label) {
        return $(Button.class).withCondition(b -> b.getAriaLabel().orElse("").equals(label)).single();
    }

    private boolean hintShown() {
        return $(Paragraph.class).withText("Unranked planets are assigned by lot.").exists();
    }

    private String label(int planet) {
        return planet + " " + name(planet);
    }

    private String name(int planet) {
        return planets.get(planet - 1).name();
    }

    private List<String> paragraphs() {
        return $(Paragraph.class).all().stream().filter(Paragraph::isVisible).map(Paragraph::getText).toList();
    }

    private int position(String username) {
        return service.overview(username).own(WaitingListType.NEW_GAME).orElseThrow().position();
    }

    private WaitingListEntry onlyEntry() {
        return entries.findAll().stream().reduce((a, b) -> {
            throw new AssertionError("more than one entry");
        }).orElseThrow();
    }

    private WaitingListEntry entryOf(String username, WaitingListType type) {
        AppUser user = users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow();
        return entries.findByUserAndListTypeAndStatus(user, type, WaitingListStatus.WAITING).orElseThrow();
    }

    private WaitingListEntry entryOfAnyStatus(String username) {
        AppUser user = users.findByUsernameKey(AppUser.usernameKey(username)).orElseThrow();
        return entries.findAll().stream().filter(e -> e.getUser().getId().equals(user.getId())).findFirst().orElseThrow();
    }

    /** The planet numbers of an entry, most wanted first (read in a transaction: lazy collection). */
    private List<Integer> preferencesOf(WaitingListEntry entry) {
        return new TransactionTemplate(transactionManager).execute(status ->
                entries.findById(entry.getId()).orElseThrow().getPreferences().stream()
                        .sorted(Comparator.comparingInt(HomePlanetPreference::getPreferenceRank))
                        .map(HomePlanetPreference::getPlanetNumber).toList());
    }
}
