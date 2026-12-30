package com.nassoman.aoe.usecases.uc022_system_resolve_combat;

import com.nassoman.aoe.evaluation.Battle;
import com.nassoman.aoe.evaluation.Battle.Loss;
import com.nassoman.aoe.evaluation.Battle.Party;
import com.nassoman.aoe.evaluation.Battle.Result;
import com.nassoman.aoe.evaluation.TurnEvaluationService;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.report.CombatOutcome;
import com.nassoman.aoe.model.report.CombatReport;
import com.nassoman.aoe.model.report.CombatStance;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.report.CombatReportRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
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
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-022: System Resolves Combat (spec/use-cases/use-case-022-system-resolve-combat.md).
 * <p>
 * The formulas are checked on {@link Battle} with figures worked out by hand; the fights
 * inside an evaluation use game "Dawn" (Alpha is player 1 on Earth, Bravo player 2).
 */
@SpringBootTest
class UC022SystemResolveCombat {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired TurnEvaluationService evaluation;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired EmpireRepository empires;
    @Autowired EmpireTurnStateRepository empireStates;
    @Autowired PlanetTurnStateRepository planetStates;
    @Autowired FleetRepository fleets;
    @Autowired CombatReportRepository combats;
    @Autowired NewsItemRepository news;
    @Autowired PlanetDistanceRepository distances;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;

    int gameNumber;

    // --- Formulas (Battle) ------------------------------------------------------------------

    @Test
    void steps4to7_theStrongerSideWinsAndTheLosersFlee() {
        Result r = resolve(List.of(attacker(30, 0), defender(10, 0, true)), 0, 100);

        assertThat(r.attackersWon()).isTrue();
        assertThat(r.attackStrength()).isEqualByComparingTo("30");
        assertThat(r.defenseStrength()).isEqualByComparingTo("10");
        assertThat(r.superiority()).as("3, capped").isEqualByComparingTo("2.5");
        // A loses INT(0.5 × (10 / 2.5) × 30 / 30) = 2, V loses INT(0.5 × (30 / 2.5) × 10 / 10) = 6
        assertThat(r.losses().get(0)).isEqualTo(new Loss(2, 0, 6 - 2 + 1, 0, 0, 0));
        assertThat(r.losses().get(1)).as("BR-05; the 4 left flee").isEqualTo(new Loss(6, 0, 2 - 6 - 1, 0, 4, 0));
        assertThat(r.landingAttackStrength()).as("no TR, no landing").isNull();
    }

    @Test
    void step3_escortsAndStep4_ownerMoraleAbove100() {
        // A: 12 FI, 10 TR → 2 escorts, 10 active. V: 4 FI on a planet with PM 150 → 4 × 1.5 = 6.
        Result r = resolve(List.of(attacker(12, 10), defender(4, 0, true)), 4, 150);

        assertThat(r.attackingFighters()).isEqualTo(10);
        assertThat(r.defenseStrength()).isEqualByComparingTo("6");
        assertThat(r.superiority()).isEqualByComparingTo("1.667");
        assertThat(r.losses().get(0).fightersLost()).as("INT(0.5 × (4 / (10/6)) × 10 / 10) = 1").isEqualTo(1);
        assertThat(r.losses().get(1).fightersLost()).as("INT(0.5 × (10 / (10/6)) × 4 / 4) = 3, exactly").isEqualTo(3);
        assertThat(r.losses().get(1).fled()).isEqualTo(1);
    }

    @Test
    void step5_onATieTheDefendersWin() {
        // 11 FI with 3 TR: 1 escort, so 10 fight against 10.
        Result r = resolve(List.of(attacker(11, 3), defender(10, 0, true)), 5, 100);

        assertThat(r.attackersWon()).isFalse();
        assertThat(r.superiority()).isEqualByComparingTo("1");
        assertThat(r.losses().get(0)).as("INT(0.5 × 10 × 10 / 10) = 5; all TR lost, the rest flee")
                .isEqualTo(new Loss(5, 3, 5 - 5 - 1, -3, 11 - 5, 0));
        assertThat(r.losses().get(1).fightersLost()).isEqualTo(5);
        assertThat(r.landingAttackStrength()).isNull();
    }

    @Test
    void step8and9_landingConquers() {
        Result r = resolve(List.of(attacker(12, 10), defender(4, 0, true)), 4, 150);

        // AS = 10 × 1 × 10/6 = 16.67 > DS = 4 × 1.5 = 6
        assertThat(r.landingAttackStrength()).isEqualByComparingTo("16.67");
        assertThat(r.landingDefenseStrength()).isEqualByComparingTo("6");
        assertThat(r.landed()).isTrue();
        assertThat(r.conqueror()).isZero();
        assertThat(r.losses().get(0).transportersLost()).as("INT(6 × 10 / 10)").isEqualTo(6);
        assertThat(r.pduDestroyed()).as("INT(16.67) = 16, never more than the 4 there").isEqualTo(4);
    }

    @Test
    void step10_landingRepelled() {
        Result r = resolve(List.of(attacker(20, 2)), 10, 200);

        assertThat(r.landed()).as("AS 2 × 2.5 = 5 against DS 10 × 2 = 20").isFalse();
        assertThat(r.losses().getFirst().transportersLost()).as("INT(20 × 2 / 2), at most the 2 brought").isEqualTo(2);
        assertThat(r.pduDestroyed()).as("INT(2 × 100 × 2.5 / 100)").isEqualTo(5);
        assertThat(r.losses().getFirst().transporterMoraleChange()).as("BR-05: −2 TR, +5 PDU").isEqualTo(3);
    }

    @Test
    void af1_alliedAttackersFightTogether() {
        Result r = resolve(List.of(attacker(20, 0), attacker(10, 0), defender(10, 0, true)), 0, 100);

        assertThat(r.losses().get(0).fightersLost()).as("INT(0.5 × 4 × 20 / 30)").isEqualTo(1);
        assertThat(r.losses().get(1).fightersLost()).as("INT(0.5 × 4 × 10 / 30)").isZero();
        assertThat(r.losses().get(2).fightersLost()).as("INT(0.5 × 8) + INT(0.5 × 4)").isEqualTo(6);
        assertThat(r.losses().get(0).fighterMoraleChange()).as("4 destroyed − 1 lost + 1 won").isEqualTo(4);
    }

    @Test
    void af2_ownerWithoutShipsLosesAirSuperiority() {
        Result r = resolve(List.of(attacker(5, 5), new Party(CombatStance.NEUTRAL, 7, 0, 100, 100, false)), 3, 100);

        assertThat(r.superiority()).isEqualByComparingTo("2.5");
        assertThat(r.losses().get(0).fightersLost()).isZero();
        assertThat(r.losses().get(1)).as("observers are not touched").isEqualTo(new Loss(0, 0, 0, 0, 0, 0));
        assertThat(r.landed()).isTrue();
        assertThat(r.losses().get(0).transportersLost()).as("INT(3 × 5 / 5)").isEqualTo(3);
    }

    @Test
    void step9_theAttackerWithTheMostTrTakesThePlanet() {
        Result r = resolve(List.of(attacker(10, 5), attacker(10, 8)), 0, 100);
        assertThat(r.conqueror()).isEqualTo(1);

        Party higherMorale = new Party(CombatStance.ATTACKS, 10, 5, 100, 120, false);
        assertThat(resolve(List.of(attacker(10, 5), higherMorale), 0, 100).conqueror()).as("then TM%").isEqualTo(1);
    }

    @Test
    void br01_onlyFighterOrTransportersFightWhereTheyBelong() {
        Result r = resolve(List.of(attacker(0, 4), defender(0, 6, true)), 0, 100);
        assertThat(r.attackersWon()).as("no FI against no FI: the attackers hold the orbit").isTrue();
        assertThat(r.losses().get(1).transportersLost()).as("losers lose their TR").isEqualTo(6);
    }

    @Test
    void rulebookExample_oneTransporterDestroysThreePdu() {
        // No defending FI: AD 2.5. 1 TR at TM% 150 destroys INT(1 × 150 × 2.5 / 100) = INT(3.75) = 3 PDU.
        Party transporter = new Party(CombatStance.ATTACKS, 1, 1, 100, 150, false);
        Result r = resolve(List.of(transporter), 10, 100);
        assertThat(r.pduDestroyed()).isEqualTo(3);
        assertThat(r.losses().getFirst().pduDestroyed()).isEqualTo(3);
    }

    // --- In the evaluation (UC-021 step 9) --------------------------------------------------

    @Test
    void inTheEvaluation_aConquestChangesOwnerAndIsPublished() {
        startGame();
        hostile(1, 2);
        // Bravo: 40 FI, 20 TR → 36 active. Earth: 15 FI, 4 TR → 14 active × PM 160% = 22.4.
        fleetAt(2, 1, 40, 20);

        evaluateTurnOne();

        CombatReport report = report(1);
        assertThat(report.getParticipants()).extracting(p -> p.getStance()).containsExactlyInAnyOrder(
                CombatStance.DEFENDS, CombatStance.ATTACKS);
        assertThat(report.getNewOwner().getPlayerNumber()).isEqualTo(2);
        assertThat(report.getOutcome()).isEqualTo(CombatOutcome.CONQUERED);
        assertThat(jdbc.queryForObject("SELECT owner_empire_id FROM planet_turn_state WHERE turn_id = ? AND planet_number = 1",
                Long.class, turn(1).getId())).isEqualTo(empire(2).getId());
        assertThat(jdbc.queryForObject("SELECT morale FROM planet_turn_state WHERE turn_id = ? AND planet_number = 1",
                Integer.class, turn(1).getId())).isEqualTo(50);
        assertThat(newsBodies(NewsCategory.OWNERSHIP_CHANGE)).containsExactly("Earth falls to Ruler 2.");

        // Alpha loses INT(0.5 × 36 / (36 / 22.4) × 14 / 14) = 11 FI, the other 4 flee. Earth is
        // Alpha's home, so they go to Alpha's other planet, Barnard's Arrow.
        assertThat(report.getParticipants().stream().filter(p -> p.getStance() == CombatStance.DEFENDS)
                .findFirst().orElseThrow().getFledToHomePlanet()).isEqualTo(4);
        Fleet retreat = transaction.execute(s -> fleets.findByTurnAndOwner(turn(1), empire(1)).stream()
                .filter(Fleet::isRetreat).findFirst().orElseThrow());
        assertThat(retreat.getDestinationPlanet()).isEqualTo(9);
        assertThat(retreat.getFighters()).isEqualTo(4);
        assertThat(retreat.getTurnsRemaining()).isEqualTo(distance(1, 9) + 1);
        assertThat(morale(2)).as("BR-05: a won battle raises FM%").isGreaterThan(100);
        assertThat(morale(1)).isLessThan(100);
    }

    @Test
    void inTheEvaluation_aConquestByTheNeutralsIsReportedAsAConquest() {
        startGame();
        // A neutral fleet of 40 FI, 20 TR attacks Earth, Alpha's home (every empire has PV 0 to the neutrals).
        jdbc.update("INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet, "
                        + "destination_planet, turns_remaining) VALUES (?, ?, NULL, 40, 20, 17, 1, 0)",
                game().getId(), turn(0).getId());

        evaluateTurnOne();

        CombatReport report = report(1);
        assertThat(report.getOutcome()).isEqualTo(CombatOutcome.CONQUERED);
        assertThat(report.getNewOwner()).isNull();
        assertThat(report.getOwnerAfter()).as("the neutrals").isNull();
        assertThat(jdbc.queryForObject("SELECT owner_empire_id FROM planet_turn_state WHERE turn_id = ? AND planet_number = 1",
                Long.class, turn(1).getId())).isNull();
        assertThat(newsBodies(NewsCategory.OWNERSHIP_CHANGE)).containsExactly("Earth falls to the neutrals.");
    }

    @Test
    void inTheEvaluation_observersOnlyScout() {
        startGame();
        fleetAt(2, 1, 5, 0); // PV 1: Bravo watches

        evaluateTurnOne();

        CombatReport report = report(1);
        assertThat(report.getAttackStrength()).isNull();
        assertThat(report.getParticipants()).extracting(p -> p.getStance() + ":" + p.getFightersLost())
                .containsExactlyInAnyOrder("DEFENDS:0", "NEUTRAL:0");
        assertThat(report.getNewOwner()).isNull();
        assertThat(report.getOutcome()).isEqualTo(CombatOutcome.HELD);
    }

    @Test
    void inTheEvaluation_alliesDefend() {
        startGame();
        hostile(1, 2);
        jdbc.update("UPDATE political_relation SET declared_value = 2 WHERE turn_id = ? AND "
                + "((from_empire_id = ? AND to_empire_id = ?) OR (from_empire_id = ? AND to_empire_id = ?))",
                turn(0).getId(), empire(1).getId(), empire(3).getId(), empire(3).getId(), empire(1).getId());
        fleetAt(2, 1, 20, 0);
        fleetAt(3, 1, 30, 0);

        evaluateTurnOne();

        CombatReport report = report(1);
        assertThat(report.getDefendingFighters()).as("Alpha's 15 FI (4 TR need 1 escort) and Charlie's 30")
                .isEqualTo(14 + 30);
        assertThat(report.getParticipants()).extracting(p -> p.getStance()).containsExactlyInAnyOrder(
                CombatStance.DEFENDS, CombatStance.DEFENDS, CombatStance.ATTACKS);
        assertThat(report.getNewOwner()).isNull();
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("hall_of_fame_entry", "rule_variant", "combat_participant", "combat_report",
                "flight_order", "production_order", "vote_ballot", "order_sheet", "gnp_entry", "news_item", "vote",
                "cargo_shipment", "fleet", "political_relation", "empire_turn_state", "planet_turn_state")) {
            jdbc.update("DELETE FROM " + table);
        }
        jdbc.update("UPDATE game SET winner_empire_id = NULL");
        for (String table : List.of("game_turn", "empire", "game", "home_planet_preference", "waiting_list_entry",
                "password_reset", "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    @BeforeEach
    void noGameYet() {
        cleanUp();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private static Result resolve(List<Party> parties, int pdu, int planetMorale) {
        return Battle.resolve(parties, pdu, planetMorale, new Random(7));
    }

    private static Party attacker(int fighters, int transporters) {
        return new Party(CombatStance.ATTACKS, fighters, transporters, 100, 100, false);
    }

    private static Party defender(int fighters, int transporters, boolean owner) {
        return new Party(CombatStance.DEFENDS, fighters, transporters, 100, 100, owner);
    }

    private void startGame() {
        AppUser hydra = users.save(account("Hydra"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
    }

    private void hostile(int a, int b) {
        jdbc.update("UPDATE political_relation SET declared_value = 0 WHERE turn_id = ? AND from_empire_id = ? AND to_empire_id = ?",
                turn(0).getId(), empire(a).getId(), empire(b).getId());
    }

    private void fleetAt(int player, int planet, int fighters, int transporters) {
        jdbc.update("INSERT INTO fleet (game_id, turn_id, owner_empire_id, fighters, transporters, origin_planet, "
                        + "destination_planet, turns_remaining) VALUES (?, ?, ?, ?, ?, ?, ?, 0)",
                game().getId(), turn(0).getId(), empire(player).getId(), fighters, transporters, player, planet);
    }

    private void evaluateTurnOne() {
        jdbc.update("UPDATE game_turn SET deadline = ? WHERE id = ?", LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1),
                turn(1).getId());
        assertThat(evaluation.startDue()).containsExactly(new TurnEvaluationService.Result.Evaluated(1, false));
    }

    private CombatReport report(int planet) {
        return transaction.execute(s -> {
            CombatReport report = combats.findByTurnAndPlanetNumber(turn(1), planet).orElseThrow();
            report.getParticipants().forEach(p -> p.getStance());
            if (report.getNewOwner() != null) {
                report.getNewOwner().getPlayerNumber();
            }
            return report;
        });
    }

    private int morale(int player) {
        return empireStates.findByEmpireAndTurn(empire(player), turn(1)).orElseThrow().getFighterMorale();
    }

    private List<String> newsBodies(NewsCategory category) {
        return jdbc.queryForList("SELECT body FROM news_item WHERE turn_id = ? AND category = ? ORDER BY id", String.class,
                turn(1).getId(), category.name());
    }

    private int distance(int from, int to) {
        return distances.findByKeyFromPlanetOrderByKeyToPlanet(from).stream().filter(d -> d.getToPlanet() == to)
                .findFirst().orElseThrow().getDistance();
    }

    private Game game() {
        return games.findByGameNumber(gameNumber).orElseThrow();
    }

    private Empire empire(int player) {
        return empires.findByGameAndPlayerNumber(game(), player).orElseThrow();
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
