package com.nassoman.aoe.usecases.uc024_gm_manage_player_changes;

import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.evaluation.TurnEvaluationService.Result;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.orders.OrderResult;
import com.nassoman.aoe.orders.OrderSheetService;
import com.nassoman.aoe.orders.OrderSheetState;
import com.nassoman.aoe.orders.OrderSheetView;
import com.nassoman.aoe.seats.SeatOffer;
import com.nassoman.aoe.seats.SeatResult;
import com.nassoman.aoe.seats.SeatService;
import com.nassoman.aoe.games.EmpireSummary;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.grid.Grid;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-024: Game Master Handles Missed Turns, Resignations and Stand-by Replacements
 * (spec/use-cases/use-case-024-gm-manage-player-changes.md).
 * <p>
 * Hydra runs the game; Alpha … Hotel are players 1 … 8. The stand-by list is Alpha (plays
 * here), Hydra (runs the game), Xray and Yankee, in that order: the first one who may take a
 * seat is Xray (BR-04, BR-06).
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC024GmManagePlayerChanges extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired OrderSheetService service;
    @Autowired SeatService seatService;
    @Autowired com.nassoman.aoe.accounts.AccountAdminService accounts;
    @Autowired GameSetupService games2;
    @Autowired RecordingMailer mailer;
    @Autowired TurnEvaluationService evaluation;
    @Autowired TurnReportService reports;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
        users.save(account("Xray"));
        users.save(account("Yankee"));
        for (String name : List.of("Alpha", "Hydra", "Xray", "Yankee")) {
            waitingList.join(name, WaitingListType.STANDBY, List.of());
        }
        mailer.reset();
    }

    @AfterEach
    void cleanUp() {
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
    void mainFlow_steps1to2_twoMissedTurnsMarkTheSeatAndTellTheGm() {
        for (int turn = 1; turn <= 2; turn++) {
            for (String player : PLAYERS.subList(1, PLAYERS.size())) {
                service.submit(gameNumber, player);
            }
            evaluate();
        }

        assertThat(sql1("SELECT consecutive_nmr FROM empire WHERE id = ?", empireId(1))).isEqualTo(2);
        assertThat(sql1("SELECT consecutive_nmr FROM empire WHERE id = ?", empireId(2))).as("reset on submit").isZero();
        assertThat(news(2)).contains("No moves received from Ruler 1.");
        EmpireSummary alpha = seat(1);
        assertThat(alpha.missedTurns()).isEqualTo(2);
        assertThat(alpha.removable()).isTrue();
        assertThat(seat(2).removable()).isFalse();
        assertThat(mailer.sent()).filteredOn(m -> m.to().equals("hydra@example.org"))
                .singleElement().satisfies(m -> {
                    assertThat(m.subject()).isEqualTo("Ashes of Empire: players missed 2 turns in game " + gameNumber);
                    assertThat(m.body()).contains("- Ruler 1 (player 1)").doesNotContain("Ruler 2");
                });
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void mainFlow_steps3to4_gmRemovesAndTheFirstEligibleStandbyGetsTheOffer() {
        sql("UPDATE empire SET consecutive_nmr = 2 WHERE id = ?", empireId(1));
        service.saveRelation(gameNumber, "Alpha", 2, 2); // a draft of the open turn
        mailer.reset();
        openGamePage();
        Grid<EmpireSummary> grid = seatGrid();
        assertThat(test(grid).getCellText(0, 6)).isEqualTo("Active");
        assertThat(test(grid).getCellText(0, 7)).isEqualTo("2");

        assertThat(seatService.remove(gameNumber, "Hydra", 2)).as("not a candidate")
                .isInstanceOf(SeatResult.Rejected.class);
        assertThat(seatService.remove(gameNumber, "Hydra", 1))
                .isEqualTo(new SeatResult.Done("Removed. The seat is offered to the first stand-by player."));

        assertThat(sqlText("SELECT CONCAT(status, ':', COALESCE(CAST(user_id AS VARCHAR), '-')) FROM empire WHERE id = ?",
                empireId(1))).isEqualTo("VACANT:-");
        assertThat(sql1("SELECT COUNT(*) FROM order_sheet WHERE empire_id = ?", empireId(1))).as("draft dropped").isZero();
        assertThat(news(0)).contains("Ruler 1 has been removed after 2 turns without orders. The empire waits for a new ruler.");
        assertThat(seat(1).offeredTo()).as("BR-04, BR-06: not Alpha, not Hydra").isEqualTo("Xray");
        assertThat(mailer.sent()).extracting(RecordingMailer.Mail::to).containsExactly("xray@example.org");

        openGamePage();
        assertThat(test(seatGrid()).getCellText(0, 6)).isEqualTo("Vacant · offered to Xray");
    }

    @Test
    @WithMockUser(username = "Xray", roles = "USER")
    void mainFlow_steps5to6_theStandbyPlayerSeesTheOfferAndAccepts() {
        seatService.leave(gameNumber, "Alpha");

        SeatOffer offer = seatService.offerFor("Xray").orElseThrow();
        assertThat(offer.playerNumber()).isEqualTo(1);
        assertThat(offer.rulerName()).isEqualTo("Ruler 1");
        assertThat(offer.planets()).isEqualTo(2);
        assertThat(offer.fighters()).isEqualTo(25);
        assertThat(seatService.offerFor("Yankee")).isEmpty();

        UI.getCurrent().navigate("games"); // the start page shown before the offer was built without it
        navigate(StartView.class);
        assertThat($(Div.class).withClassName("seat-offer").single().getElement().getTextRecursively())
                .contains("A seat is offered to you", "Player 1 · Ruler 1", "Planets2");
        test($(Button.class).withText("Accept seat").single()).click();

        assertThat(sqlText("SELECT CONCAT(e.status, ':', u.username, ':', e.consecutive_nmr, ':', "
                + "COALESCE(CAST(e.offered_entry_id AS VARCHAR), '-')) FROM empire e JOIN app_user u ON u.id = e.user_id "
                + "WHERE e.id = ?", empireId(1))).isEqualTo("ACTIVE:Xray:0:-");
        assertThat(sqlText("SELECT w.status FROM waiting_list_entry w JOIN app_user u ON u.id = w.user_id "
                + "WHERE u.username = 'Xray' AND w.list_type = 'STANDBY'")).isEqualTo("ASSIGNED");
        assertThat(news(0)).contains("A new ruler has taken over the empire of Ruler 1.");
        assertThat(service.state(gameNumber, "Xray")).as("can give orders").isPresent();
        assertThat(reports.report(gameNumber, "Xray", 0)).as("sees the history").isPresent();
        assertThat($(Div.class).withClassName("seat-offer").exists()).isFalse();
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_thePlayerLeaves() {
        service.saveRelation(gameNumber, "Alpha", 2, 2);
        // the order sheet no longer offers it: "Leave game" is on the game's card on the start page
        openOrders();
        assertThat($(Button.class).withText("Leave game").exists()).isFalse();

        navigate(StartView.class);
        test($(Button.class).withText("Leave game").single()).click();
        ConfirmDialog dialog = $(ConfirmDialog.class).single();
        assertThat(dialog.getElement().getProperty("header")).isEqualTo("Leave game " + gameNumber + ", \"" + game().getName() + "\"?");
        test(dialog).confirm();

        assertThat(getCurrentView()).isInstanceOf(StartView.class);
        assertThat($(Button.class).withText("Leave game").exists()).as("the game left the dashboard").isFalse();
        assertThat(sqlText("SELECT status FROM empire WHERE id = ?", empireId(1))).isEqualTo("VACANT");
        assertThat(service.state(gameNumber, "Alpha")).isEmpty();
        assertThat(news(0)).contains("Ruler 1 has left the game. The empire waits for a new ruler.");
        assertThat(seat(1).offeredTo()).isEqualTo("Xray");
        assertThat(mailer.sent()).filteredOn(m -> m.to().equals("hydra@example.org")).singleElement()
                .satisfies(m -> assertThat(m.body()).contains("The seat is offered to the first stand-by player."));
    }

    @Test
    void af2_aDeclineGoesToTheEndOfTheListAndTheNextGetsTheOffer() {
        seatService.leave(gameNumber, "Alpha");

        assertThat(seatService.decline("Xray", gameNumber)).isInstanceOf(SeatResult.Done.class);

        assertThat(seat(1).offeredTo()).isEqualTo("Yankee");
        assertThat(position("Xray")).isGreaterThan(position("Yankee"));
        assertThat(seatService.offerFor("Xray")).isEmpty();
        assertThat(seatService.accept("Xray", gameNumber)).isInstanceOf(SeatResult.Rejected.class);
    }

    @Test
    void af2_leavingTheStandbyListPassesTheOfferOn() {
        seatService.leave(gameNumber, "Alpha");

        waitingList.withdraw("Xray", WaitingListType.STANDBY);

        assertThat(seat(1).offeredTo()).isEqualTo("Yankee");
    }

    @Test
    void af3_withoutStandbyPlayersTheSeatStaysVacantAndCountsAsNmr() {
        for (String name : List.of("Xray", "Yankee")) {
            waitingList.withdraw(name, WaitingListType.STANDBY);
        }
        seatService.leave(gameNumber, "Alpha");

        assertThat(seat(1).offeredTo()).isNull();
        assertThat(seat(1).offerable()).isTrue();
        assertThat(mailer.last().body()).contains("No stand-by player is available. The seat stays vacant.");
        assertThat(seatService.offer(gameNumber, "Hydra", 1))
                .isEqualTo(new SeatResult.Rejected("No stand-by player is available. The seat stays vacant."));

        evaluate();
        assertThat(sql1("SELECT consecutive_nmr FROM empire WHERE id = ?", empireId(1))).isEqualTo(1);
        assertThat(sql1("SELECT COUNT(*) FROM planet_turn_state p JOIN game_turn t ON t.id = p.turn_id "
                + "WHERE t.turn_number = 1 AND p.owner_empire_id = ?", empireId(1))).as("its planets remain").isEqualTo(2);

        waitingList.join("Xray", WaitingListType.STANDBY, List.of());
        assertThat(seatService.offer(gameNumber, "Hydra", 1)).isInstanceOf(SeatResult.Done.class);
        assertThat(seat(1).offeredTo()).isEqualTo("Xray");
        assertThat(seatService.offer(gameNumber, "Hydra", 1)).as("one offer at a time")
                .isInstanceOf(SeatResult.Rejected.class);
    }

    // --- Offers that are not answered (2026-12-24) -----------------------------------------

    @Test
    void offers_passOnAfterSevenDaysWithoutAnAnswer() {
        seatService.leave(gameNumber, "Alpha");
        assertThat(seat(1).offeredTo()).isEqualTo("Xray");
        sql("UPDATE empire SET offered_at = ? WHERE id = ?", Instant.now().minus(6, ChronoUnit.DAYS), empireId(1));
        assertThat(seatService.expireOffers()).as("still open after 6 days").isZero();
        mailer.reset();

        sql("UPDATE empire SET offered_at = ? WHERE id = ?", Instant.now().minus(8, ChronoUnit.DAYS), empireId(1));
        assertThat(seatService.offerFor("Xray")).as("no longer shown").isEmpty();
        assertThat(seatService.accept("Xray", gameNumber)).isInstanceOf(SeatResult.Rejected.class);

        assertThat(seatService.expireOffers()).isEqualTo(1);

        assertThat(seat(1).offeredTo()).isEqualTo("Yankee");
        assertThat(position("Xray")).as("as if declined").isGreaterThan(position("Yankee"));
        assertThat(mailer.sent()).anySatisfy(m -> {
            assertThat(m.to()).isEqualTo("xray@example.org");
            assertThat(m.subject()).contains("has expired");
        });
        assertThat(mailer.sent()).anySatisfy(m -> assertThat(m.to()).isEqualTo("yankee@example.org"));
    }

    @Test
    void offers_withoutAnyoneLeft_theGmIsTold() {
        waitingList.withdraw("Yankee", WaitingListType.STANDBY);
        seatService.leave(gameNumber, "Alpha");
        sql("UPDATE empire SET offered_at = ? WHERE id = ?", Instant.now().minus(8, ChronoUnit.DAYS), empireId(1));
        mailer.reset();

        seatService.expireOffers();

        assertThat(seat(1).offeredTo()).isNull();
        assertThat(seat(1).offerable()).isTrue();
        assertThat(mailer.sent()).anySatisfy(m -> {
            assertThat(m.to()).isEqualTo("hydra@example.org");
            assertThat(m.body()).contains("Xray did not answer within 7 days to the offer of the seat of", "No stand-by player");
        });
    }

    @Test
    @WithMockUser(username = "Xray", roles = "USER")
    void offers_theCardSaysByWhenToAnswer() {
        seatService.leave(gameNumber, "Alpha");

        UI.getCurrent().navigate("games"); // the start page shown before the offer was built without it
        navigate(StartView.class);

        assertThat($(Div.class).withClassName("seat-offer").single().getElement().getTextRecursively()).contains("Answer by");
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void offers_theGmWithdrawsAnOffer() {
        seatService.leave(gameNumber, "Alpha");
        openGamePage();
        Grid<EmpireSummary> grid = seatGrid();
        int actions = grid.getColumns().size() - 1;
        assertThat(test(grid).getCellComponent(0, actions).getElement().getTextRecursively()).contains("Withdraw offer");
        assertThat(test(grid).getCellComponent(1, actions).getElement().getTextRecursively()).doesNotContain("Withdraw offer");
        mailer.reset();

        assertThat(seatService.withdrawOffer(gameNumber, "Hydra", 1))
                .isEqualTo(new SeatResult.Done("Offer withdrawn. The seat is offered to the next stand-by player."));

        assertThat(seat(1).offeredTo()).isEqualTo("Yankee");
        assertThat(position("Xray")).isGreaterThan(position("Yankee"));
        assertThat(mailer.sent()).anySatisfy(m -> {
            assertThat(m.to()).isEqualTo("xray@example.org");
            assertThat(m.body()).contains("The game master has withdrawn the offer");
        });
        assertThat(seatService.withdrawOffer(gameNumber, "Bravo", 1)).as("only the GM").isInstanceOf(SeatResult.NotFound.class);
        assertThat(seatService.withdrawOffer(gameNumber, "Hydra", 2)).as("no offer")
                .isEqualTo(new SeatResult.Rejected("This seat has no open offer."));
    }

    @Test
    void offers_disablingTheAccountPassesTheOfferOn_andTheEntryKeepsItsPlace() {
        AppUser boss = account("boss");
        boss.setRole(com.nassoman.aoe.model.user.Role.ADMIN);
        users.save(boss);
        seatService.leave(gameNumber, "Alpha");
        int place = position("Xray");

        accounts.disable("boss", users.findByUsernameKey("xray").orElseThrow().getId(),
                com.nassoman.aoe.accounts.AccountStatus.ACTIVE, null);

        assertThat(seat(1).offeredTo()).isEqualTo("Yankee");
        assertThat(position("Xray")).isEqualTo(place);
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br02_playersLeaveWithoutTheGm_othersCannotActForThem() {
        assertThat(seatService.remove(gameNumber, "Bravo", 1)).as("not the GM").isInstanceOf(SeatResult.NotFound.class);
        assertThat(seatService.leave(gameNumber, "Hydra")).as("no seat").isInstanceOf(SeatResult.NotFound.class);
        assertThat(seatService.leave(gameNumber, "Alpha")).isEqualTo(new SeatResult.Done("You have left the game."));
        assertThat(seatService.leave(gameNumber, "Alpha")).as("only once").isInstanceOf(SeatResult.NotFound.class);
    }

    @Test
    void br04_aStandbyPlayerIsNeverOfferedTwoSeats() {
        seatService.leave(gameNumber, "Alpha");
        seatService.leave(gameNumber, "Bravo");

        assertThat(seat(1).offeredTo()).isEqualTo("Xray");
        assertThat(seat(2).offeredTo()).isEqualTo("Yankee");
    }

    @Test
    void br07_aDisabledAccountCanBeRemovedAtOnce() {
        sql("UPDATE app_user SET enabled = FALSE WHERE username = 'Bravo'");

        assertThat(seat(2).accountDisabled()).isTrue();
        assertThat(seat(2).removable()).isTrue();
        assertThat(seatService.remove(gameNumber, "Hydra", 2)).isInstanceOf(SeatResult.Done.class);
        assertThat(news(0)).contains("Ruler 2 has been removed from the game. The empire waits for a new ruler.");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private void openOrders() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/orders");
        assertThat(getCurrentView()).isInstanceOf(OrderSheetView.class);
    }

    private void openGamePage() {
        navigate(StartView.class);
        UI.getCurrent().navigate("games/" + gameNumber + "/admin");
        assertThat(getCurrentView()).isInstanceOf(GameAdminView.class);
    }

    @SuppressWarnings("unchecked")
    private Grid<EmpireSummary> seatGrid() {
        return $(Grid.class).withClassName("game-seats").single();
    }

    private EmpireSummary seat(int player) {
        return games2.overview(gameNumber).orElseThrow().empires().get(player - 1);
    }

    private int position(String username) {
        return sql1("SELECT w.list_position FROM waiting_list_entry w JOIN app_user u ON u.id = w.user_id "
                + "WHERE u.username = ? AND w.list_type = 'STANDBY'", username);
    }

    private List<String> news(int turnNumber) {
        return jdbc.queryForList("SELECT body FROM news_item WHERE turn_id = ? ORDER BY id", String.class,
                turn(turnNumber).getId());
    }

    private long empireId(int player) {
        return jdbc.queryForObject("SELECT id FROM empire WHERE game_id = ? AND player_number = ?", Long.class,
                game().getId(), player);
    }

    private void passDeadline() {
        sql("UPDATE game_turn SET deadline = ? WHERE game_id = ? AND status = 'OPEN'",
                LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1), game().getId());
    }

    private List<Result> evaluate() {
        passDeadline();
        return evaluation.startDue();
    }

    private void sql(String statement, Object... args) {
        jdbc.update(statement, args);
    }

    private int sql1(String query, Object... args) {
        return jdbc.queryForObject(query, Integer.class, args);
    }

    @Test
    void af1_onlyRunningGamesOfferLeaving_andCancelKeepsTheSeat() {
        navigate(StartView.class);
        UI.getCurrent().refreshCurrentRoute(true); // the test UI starts on this page, drawn before the game existed
        test($(Button.class).withText("Leave game").single()).click();
        ConfirmDialog dialog = $(ConfirmDialog.class).single();
        test(dialog).cancel();
        assertThat(sqlText("SELECT status FROM empire WHERE id = ?", empireId(1))).isEqualTo("ACTIVE");

        // a seat the player already left shows no button
        seatService.leave(gameNumber, "Alpha");
        UI.getCurrent().refreshCurrentRoute(true);
        assertThat($(Button.class).withText("Leave game").exists()).isFalse();
    }

    private String sqlText(String query, Object... args) {
        return jdbc.queryForObject(query, String.class, args);
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private GameTurn turn(int number) {
        return turns.findByGameAndTurnNumber(game(), number).orElseThrow();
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
