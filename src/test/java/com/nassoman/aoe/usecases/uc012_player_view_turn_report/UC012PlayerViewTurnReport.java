package com.nassoman.aoe.usecases.uc012_player_view_turn_report;

import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.home.StartView;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.communication.SecretMessage;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import com.nassoman.aoe.model.game.CargoShipment;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.report.CombatOutcome;
import com.nassoman.aoe.model.report.CombatParticipant;
import com.nassoman.aoe.model.report.CombatReport;
import com.nassoman.aoe.model.report.CombatStance;
import com.nassoman.aoe.model.report.SpyReport;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.report.TurnReport;
import com.nassoman.aoe.report.TurnReportService;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.communication.SecretMessageRepository;
import com.nassoman.aoe.repository.galaxy.CargoTypeRepository;
import com.nassoman.aoe.repository.galaxy.PlanetTemplateRepository;
import com.nassoman.aoe.repository.game.CargoShipmentRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.FleetRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.game.PoliticalRelationRepository;
import com.nassoman.aoe.repository.report.CombatReportRepository;
import com.nassoman.aoe.repository.report.SpyReportRepository;
import com.nassoman.aoe.repository.user.AppUserRepository;
import com.nassoman.aoe.usecases.uc028_visitor_register_account.RecordingMailer;
import com.nassoman.aoe.waitinglist.WaitingListService;
import com.vaadin.browserless.SpringBrowserlessTest;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.flow.router.RouterLink;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-012: Player Views the Turn Report (spec/use-cases/use-case-012-player-view-turn-report.md).
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1 (Earth), Bravo
 * player 2 and so on.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC012PlayerViewTurnReport extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired TurnReportService service;
    @Autowired GameSetupService setup;
    @Autowired GameCreationService gameCreation;
    @Autowired WaitingListService waitingList;
    @Autowired GameRepository games;
    @Autowired GameTurnRepository turns;
    @Autowired EmpireRepository empires;
    @Autowired EmpireTurnStateRepository empireStates;
    @Autowired PlanetTurnStateRepository planetStates;
    @Autowired PoliticalRelationRepository relations;
    @Autowired FleetRepository fleets;
    @Autowired CargoShipmentRepository cargo;
    @Autowired CargoTypeRepository cargoTypes;
    @Autowired CombatReportRepository combats;
    @Autowired SpyReportRepository spies;
    @Autowired SecretMessageRepository messages;
    @Autowired NewsItemRepository news;
    @Autowired PlanetTemplateRepository planets;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    int gameNumber;

    @BeforeEach
    void setUp() {
        cleanUp();
        AppUser hydra = users.save(account("Hydra"));
        users.save(account("Medusa"));
        for (int i = 0; i < PLAYERS.size(); i++) {
            users.save(account(PLAYERS.get(i)));
            waitingList.join(PLAYERS.get(i), WaitingListType.NEW_GAME, List.of(i + 1));
        }
        gameNumber = ((CreateGameResult.Created) gameCreation.createGame("Dawn", hydra.getId())).gameNumber();
        List<Long> seats = setup.candidates(gameNumber).stream().map(SetupCandidate::entryId).toList();
        setup.start(gameNumber, "Hydra", seats, Instant.now().plus(7, ChronoUnit.DAYS), NeutralStrategies.DEFAULT, List.of());
    }

    @AfterEach
    void cleanUp() {
        for (String table : List.of("combat_participant", "combat_report", "spy_report", "secret_message", "cargo_shipment",
                "gnp_entry", "news_item", "vote", "fleet", "political_relation", "empire_turn_state", "planet_turn_state",
                "game_turn", "empire", "game", "home_planet_preference", "waiting_list_entry", "password_reset",
                "email_confirmation", "app_user")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    // --- Main flow --------------------------------------------------------------------------

    @Test
    void mainFlow_openTheReportFromTheStartPage() {
        navigate("games/" + gameNumber + "/report", TurnReportView.class); // leave the start page built before setUp
        navigate(StartView.class);

        RouterLink link = $(RouterLink.class).withClassName("dashboard-game").single(); // UC-005
        UI.getCurrent().navigate(link.getHref());

        assertThat(getCurrentView()).isInstanceOf(TurnReportView.class);
        assertThat($(H1.class).single().getText()).isEqualTo("Ruler 1, turn 0");
        assertThat(tabLabels()).containsExactly("Overview", "Map", "Planets", "Fleets", "GNP", "Galactic Media"); // Map: UC-035
    }

    @Test
    void mainFlow_steps1and2_latestTurnAndHeader() {
        TurnReport report = report(null);

        assertThat(report.turnNumber()).isZero();
        assertThat(report.rulerName()).isEqualTo("Ruler 1");
        assertThat(report.gameNumber()).isEqualTo(gameNumber);
        assertThat(report.nextDeadline()).isAfter(Instant.now());
        assertThat(report.playerNumber()).isEqualTo(1);
    }

    @Test
    void mainFlow_step3_effectivePv() {
        setDeclaredPv(1, 2, 2);  // Alpha wants alliance with Bravo, Bravo stays neutral

        TurnReport report = report(null);

        assertThat(report.relations()).hasSize(8);
        assertThat(report.relations().get(1).pv()).as("min(2, 1)").isEqualTo(1);
        assertThat(report.relations().getFirst().pv()).as("to oneself").isEqualTo(1);
    }

    @Test
    void mainFlow_step4_ownPlanets() {
        TurnReport.Planet earth = report(null).planets().getFirst();

        assertThat(earth.number()).isEqualTo(1);
        assertThat(earth.name()).isEqualTo("Earth");
        assertThat(earth.owner()).isEqualTo("Ruler 1");
        assertThat(earth.gip()).isEqualTo(26);
        assertThat(earth.morale()).isEqualTo(150);
        assertThat(earth.workforce()).isEqualTo(240);
        assertThat(earth.homeDefense()).isEqualTo(6);
        assertThat(List.of(earth.fuel(), earth.ore(), earth.rare())).containsOnly(30);
        assertThat(List.of(earth.fuelPlants(), earth.orePlants(), earth.rarePlants())).containsOnly(3);
        assertThat(earth.fighterYards()).isEqualTo(6);
        assertThat(earth.transporterYards()).isEqualTo(3);
        assertThat(earth.fighters()).isEqualTo(15);
        assertThat(earth.transporters()).isEqualTo(4);
    }

    @Test
    void mainFlow_step5_gnpTableOfAllEmpires() {
        List<TurnReport.Gnp> table = report(null).gnp();

        assertThat(table).hasSize(8).allSatisfy(row -> {
            assertThat(row.ranks()).hasSize(12).allMatch(rank -> rank >= 1 && rank <= 8);
            assertThat(row.gnp()).isBetween(java.math.BigDecimal.ONE, java.math.BigDecimal.valueOf(8));
        });
        assertThat(table).extracting(TurnReport.Gnp::position).isSorted();
    }

    @Test
    void mainFlow_step6_fleetsByDestinationAndCargo() {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            Empire alpha = empire(game, 1);
            fleets.save(fleet(game, turn0, alpha, 20, 5, 0, 3)); // to planet 20, D+2
            CargoShipment shipment = new CargoShipment();
            shipment.setGame(game);
            shipment.setTurn(turn0);
            shipment.setCargoType(cargoTypes.findById("C5").orElseThrow());
            shipment.setShipCount(2);
            shipment.setOriginPlanet(2);
            shipment.setDestinationPlanet(9);
            shipment.setTurnsRemaining(1);
            cargo.save(shipment);
        });

        TurnReport report = report(null);

        assertThat(report.fleets().getFirst().destination()).isEqualTo("1 Earth");
        assertThat(report.fleets().getFirst().ships()).singleElement()
                .isEqualTo(new TurnReport.Ships("I", 15, 4));
        assertThat(report.fleets()).anySatisfy(group -> {
            assertThat(group.destination()).startsWith("20 ");
            assertThat(group.ships()).containsExactly(new TurnReport.Ships("D+2", 5, 0));
        });
        assertThat(report.cargo()).singleElement().satisfies(c -> {
            assertThat(c.type()).isEqualTo("C5");
            assertThat(c.ships()).isEqualTo(2);
            assertThat(c.origin()).isEqualTo("2 Crab");
            assertThat(c.stage()).as("arrives with the next evaluation, like a fleet in D").isEqualTo("D");
        });
    }

    @Test
    void mainFlow_step7_statusReport() {
        TurnReport.Status status = report(null).status();
        List<PlanetTemplate> own = planets.findAllByOrderByPlanetNumber().stream()
                .filter(p -> Integer.valueOf(1).equals(p.getInitialOwnerPlayerNumber())).toList();

        assertThat(status.planets()).isEqualTo(own.size());
        assertThat(status.workforce()).isEqualTo(own.stream().mapToInt(PlanetTemplate::getInitialWorkforce).sum());
        assertThat(status.stockPiles()).isEqualTo(own.size() * 90);
        assertThat(status.fighters()).isEqualTo(own.stream().mapToInt(PlanetTemplate::getInitialFighters).sum());
        assertThat(status.fighterMorale()).isEqualTo(100);
        assertThat(status.transporterMorale()).isEqualTo(100);
        assertThat(status.politicalPoints()).isZero();
    }

    @Test
    void mainFlow_step8_combatReportsWhereInvolved() {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            combats.save(combat(game, turn0, 9, empire(game, 1), empire(game, 4)));   // Alpha defends against Delta
            combats.save(combat(game, turn0, 13, empire(game, 5), empire(game, 6)));  // Echo and Foxtrot only
        });

        TurnReport report = report(null);

        assertThat(report.combats()).singleElement().satisfies(c -> {
            assertThat(c.planet()).startsWith("9 ");
            assertThat(c.participants()).extracting(TurnReport.Participant::empire).containsExactlyInAnyOrder("Ruler 1", "Ruler 4");
            assertThat(c.result()).isEqualTo("The planet stays with Ruler 1.");
        });
        navigate("games/" + gameNumber + "/report", TurnReportView.class);
        assertThat(tabLabels()).contains("Combat");
    }

    @Test
    void mainFlow_step8_theCombatResultMatchesTheGalacticMedia() {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            CombatReport conquest = combat(game, turn0, 9, empire(game, 1), empire(game, 4));
            conquest.setOutcome(CombatOutcome.CONQUERED);
            conquest.setNewOwner(empire(game, 4));
            combats.save(conquest);
            CombatReport neutrals = combat(game, turn0, 1, empire(game, 1), null);   // "Earth falls to the neutrals."
            neutrals.setOutcome(CombatOutcome.CONQUERED);
            combats.save(neutrals);
            CombatReport revolution = combat(game, turn0, 3, empire(game, 1), empire(game, 2)); // "Revolution on …!"
            revolution.setOutcome(CombatOutcome.BROKE_AWAY);
            combats.save(revolution);
        });

        assertThat(report(null).combats()).extracting(TurnReport.Combat::result).containsExactlyInAnyOrder(
                "Conquered by Ruler 4.",
                "Conquered by the neutrals.",
                "The landing is repelled, but the population revolts: the planet breaks away from Ruler 1 and becomes neutral.");
    }

    @Test
    void mainFlow_step9_allyReports() {
        setDeclaredPv(1, 2, 2);
        setDeclaredPv(2, 1, 2);
        inGame(game -> fleets.save(fleet(game, turn(game, 0), empire(game, 2), 30, 5, 0, 2))); // below the threshold

        TurnReport report = report(null);

        assertThat(report.allies()).singleElement().satisfies(ally -> {
            assertThat(ally.playerNumber()).isEqualTo(2);
            assertThat(ally.relations()).hasSize(8);
            assertThat(ally.fleets()).extracting(TurnReport.FleetGroup::destination)
                    .as("home fleet of 15 FI reaches 2 × 0 + 10; 5 FI to planet 30 do not")
                    .contains("2 Crab").noneMatch(d -> d.startsWith("30 "));
        });
    }

    @Test
    void mainFlow_step10_spyReportsAndSecretMessages() {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            SpyReport spy = new SpyReport();
            spy.setGame(game);
            spy.setTurn(turn0);
            spy.setEmpire(empire(game, 1));
            spy.setPlanetNumber(17);
            spy.setSnapshot(planetStates.findByTurnAndPlanetNumber(turn0, 17).orElseThrow());
            spies.save(spy);
            messages.save(message(game, turn0, empire(game, 3), empire(game, 1), "We should talk.", false, true));
            messages.save(message(game, turn0, empire(game, 4), empire(game, 1), "Not yet delivered.", true, false));
            messages.save(message(game, turn0, empire(game, 3), empire(game, 2), "For Bravo only.", true, true));
        });

        TurnReport report = report(null);

        assertThat(report.spyReports()).singleElement().satisfies(p -> {
            assertThat(p.number()).isEqualTo(17);
            assertThat(p.owner()).isEqualTo("Neutral");
        });
        assertThat(report.messages()).singleElement().satisfies(m -> {
            assertThat(m.body()).isEqualTo("We should talk.");
            assertThat(m.sender()).as("sender hidden").isEqualTo("Unknown sender");
        });
    }

    @Test
    void mainFlow_step11_galacticMedia() {
        TurnReport report = report(null);

        assertThat(report.news()).singleElement().satisfies(item -> {
            assertThat(item.source()).isEqualTo("Galactic Media");
            assertThat(item.body()).contains("has begun");
        });
    }

    @Test
    void mainFlow_turnSelector() {
        addTurnOne(true);
        navigate("games/" + gameNumber + "/report", TurnReportView.class);
        assertThat($(H1.class).single().getText()).isEqualTo("Sun King, turn 1");

        @SuppressWarnings("unchecked") Select<Integer> select = $(Select.class).single();
        test(select).selectItem("Turn 0");

        assertThat($(H1.class).single().getText()).isEqualTo("Ruler 1, turn 0");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    void af1_resignedEmpire_reportsUpToLastTurnThenOnlyMedia() {
        addTurnOne(false);
        inGame(game -> {
            Empire alpha = empire(game, 1);
            alpha.setStatus(EmpireStatus.RESIGNED);
            empires.save(alpha);
        });

        TurnReport latest = report(null);
        assertThat(latest.turnNumber()).as("last turn taken part in").isZero();
        assertThat(latest.turns()).containsExactly(0, 1);

        TurnReport later = report(1);
        assertThat(later.participating()).isFalse();
        assertThat(later.planets()).isEmpty();
        assertThat(later.news()).extracting(TurnReport.News::body).containsExactly("Ruler 1 has left the game.");

        navigate("games/" + gameNumber + "/report/1", TurnReportView.class);
        assertThat(paragraphs()).contains("Your empire was no longer in the game in this turn. Only the Galactic Media is shown.");
        assertThat(tabLabels()).containsExactly("Galactic Media");
    }

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void af2_noEmpire_notFound() {
        assertThat(service.report(gameNumber, "Medusa", null)).isEmpty();
        assertThat(notFound("games/" + gameNumber + "/report")).isTrue();
        assertThat(notFound("games/999/report")).isTrue();
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void af2_gameMasterHasNoEmpire() {
        assertThat(notFound("games/" + gameNumber + "/report")).as("the GM sees the empires through UC-007").isTrue();
    }

    @Test
    void af2_unevaluatedTurn_notFound() {
        assertThat(notFound("games/" + gameNumber + "/report/1")).as("turn 1 is still open").isTrue();
    }

    @Test
    void af3_emptySectionsAreHidden() {
        navigate("games/" + gameNumber + "/report", TurnReportView.class);

        assertThat(tabLabels()).doesNotContain("Combat", "Intelligence");
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_onlyOwnPlanetDetails() {
        TurnReport report = report(null);

        List<Integer> own = planets.findAllByOrderByPlanetNumber().stream()
                .filter(p -> Integer.valueOf(1).equals(p.getInitialOwnerPlayerNumber()))
                .map(PlanetTemplate::getPlanetNumber).toList();
        assertThat(report.planets()).extracting(TurnReport.Planet::number).containsExactlyElementsOf(own);
        assertThat(report.spyReports()).isEmpty();
    }

    @Test
    void br02_politicalPointsOnlyInOwnStatus() {
        inGame(game -> {
            EmpireTurnState bravo = empireStates.findByEmpireAndTurn(empire(game, 2), turn(game, 0)).orElseThrow();
            bravo.setPoliticalPoints(7);
            empireStates.save(bravo);
        });

        TurnReport report = report(null);

        assertThat(report.status().politicalPoints()).isZero();
        assertThat(report.gnp()).allSatisfy(row -> assertThat(row.ranks()).hasSize(12)); // ranks only, no values
    }

    @Test
    void br03_br04_allyReportWithoutOrders_onlyForMutualAlliance() {
        setDeclaredPv(1, 3, 2); // one-sided: no ally report

        assertThat(report(null).allies()).isEmpty();
    }

    @Test
    void br05_readingChangesNothing() {
        long before = planetStates.count() + empireStates.count() + fleets.count() + news.count();

        report(null);
        navigate("games/" + gameNumber + "/report", TurnReportView.class);

        assertThat(planetStates.count() + empireStates.count() + fleets.count() + news.count()).isEqualTo(before);
    }

    @Test
    void br06_playerPressShowsOnlyTheSignature() {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            NewsItem press = newsItem(game, turn0, NewsSource.PLAYER, "The stars belong to the brave.", ReviewStatus.PUBLISHED);
            press.setAuthorEmpire(empire(game, 3));
            press.setSignature("The Watcher");
            news.save(press);
            news.save(newsItem(game, turn0, NewsSource.PLAYER, "Still under review.", ReviewStatus.PENDING));
            NewsItem forBravo = newsItem(game, turn0, NewsSource.GAME_MASTER, "Only for Bravo.", ReviewStatus.PUBLISHED);
            forBravo.setRecipientEmpire(empire(game, 2));
            news.save(forBravo);
        });

        List<TurnReport.News> media = report(null).news();

        assertThat(media).extracting(TurnReport.News::body).containsExactly(media.getFirst().body(), "The stars belong to the brave.");
        assertThat(media.get(1).source()).isEqualTo("The Watcher");
        assertThat(media.toString()).doesNotContain("Ruler 3");
    }

    @Test
    void br07_namesAsInTheSelectedTurn() {
        addTurnOne(true);

        assertThat(report(1).rulerName()).isEqualTo("Sun King");
        assertThat(report(1).planets().getFirst().name()).isEqualTo("New Earth");
        assertThat(report(0).rulerName()).isEqualTo("Ruler 1");
        assertThat(report(0).planets().getFirst().name()).isEqualTo("Earth");
    }

    // --- Helpers ----------------------------------------------------------------------------

    private TurnReport report(Integer turn) {
        return service.report(gameNumber, "Alpha", turn).orElseThrow();
    }

    /**
     * Turn 1 as if evaluated: all empires keep their state, Alpha renamed itself and Earth.
     * Without Alpha, its empire has no state in turn 1 and a news item says it left.
     */
    private void addTurnOne(boolean withAlpha) {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            GameTurn turn1 = turn(game, 1);
            turn1.setStatus(TurnStatus.EVALUATED);
            turn1.setEvaluatedAt(Instant.now());
            turns.save(turn1);
            GameTurn turn2 = new GameTurn();
            turn2.setGame(game);
            turn2.setTurnNumber(2);
            turn2.setStatus(TurnStatus.OPEN);
            turn2.setDeadline(Instant.now().plus(14, ChronoUnit.DAYS));
            turn2.setOpenedAt(Instant.now());
            turns.save(turn2);
            game.setCurrentTurnNumber(1);
            games.save(game);
            for (EmpireTurnState old : empireStates.findByTurn(turn0)) {
                if (!withAlpha && old.getEmpire().getPlayerNumber() == 1) {
                    continue;
                }
                EmpireTurnState copy = new EmpireTurnState();
                copy.setEmpire(old.getEmpire());
                copy.setTurn(turn1);
                copy.setRulerName(old.getEmpire().getPlayerNumber() == 1 ? "Sun King" : old.getRulerName());
                copy.setEmpireName(old.getEmpireName());
                copy.setHomePlanetNumber(old.getHomePlanetNumber());
                copy.setFighterMorale(100);
                copy.setTransporterMorale(100);
                empireStates.save(copy);
            }
            if (withAlpha) {
                PlanetTurnState earth = planetStates.findByTurnAndPlanetNumber(turn0, 1).orElseThrow();
                PlanetTurnState renamed = new PlanetTurnState();
                renamed.setGame(game);
                renamed.setTurn(turn1);
                renamed.setPlanetNumber(1);
                renamed.setOwner(earth.getOwner());
                renamed.setName("New Earth");
                renamed.setWorkforce(earth.getWorkforce());
                renamed.setProductionRate(earth.getProductionRate());
                renamed.setMorale(earth.getMorale());
                renamed.setGip(earth.getGip());
                renamed.setGipHighWater(earth.getGipHighWater());
                renamed.setHomeDefense(earth.getHomeDefense());
                planetStates.save(renamed);
            } else {
                news.save(newsItem(game, turn1, NewsSource.SYSTEM, "Ruler 1 has left the game.", ReviewStatus.PUBLISHED));
            }
        });
    }

    private void setDeclaredPv(int from, int to, int value) {
        inGame(game -> relations.findByTurnAndFromEmpireAndToEmpire(turn(game, 0), empire(game, from), empire(game, to))
                .ifPresent(relation -> {
                    relation.setDeclaredValue(value);
                    relations.save(relation);
                }));
    }

    private void inGame(Consumer<Game> change) {
        new TransactionTemplate(transactionManager).executeWithoutResult(s ->
                change.accept(games.findByGameNumber(gameNumber).orElseThrow()));
    }

    private GameTurn turn(Game game, int number) {
        return turns.findByGameAndTurnNumber(game, number).orElseThrow();
    }

    private Empire empire(Game game, int playerNumber) {
        return empires.findByGameAndPlayerNumber(game, playerNumber).orElseThrow();
    }

    private static Fleet fleet(Game game, GameTurn turn, Empire owner, int destination, int fighters, int transporters,
                               int turnsRemaining) {
        Fleet fleet = new Fleet();
        fleet.setGame(game);
        fleet.setTurn(turn);
        fleet.setOwner(owner);
        fleet.setOriginPlanet(owner.getPlayerNumber());
        fleet.setDestinationPlanet(destination);
        fleet.setFighters(fighters);
        fleet.setTransporters(transporters);
        fleet.setTurnsRemaining(turnsRemaining);
        return fleet;
    }

    private static CombatReport combat(Game game, GameTurn turn, int planet, Empire defender, Empire attacker) {
        CombatReport report = new CombatReport();
        report.setGame(game);
        report.setTurn(turn);
        report.setPlanetNumber(planet);
        report.setOwner(defender);
        report.setPdu(4);
        report.addCombatParticipant(participant(defender, CombatStance.DEFENDS, 10));
        report.addCombatParticipant(participant(attacker, CombatStance.ATTACKS, 12));
        return report;
    }

    private static CombatParticipant participant(Empire empire, CombatStance stance, int fighters) {
        CombatParticipant participant = new CombatParticipant();
        participant.setEmpire(empire);
        participant.setStance(stance);
        participant.setFighters(fighters);
        participant.setFightersLost(fighters / 2);
        return participant;
    }

    private static SecretMessage message(Game game, GameTurn turn, Empire from, Empire to, String body,
                                         boolean showSender, boolean delivered) {
        SecretMessage message = new SecretMessage();
        message.setGame(game);
        message.setTurn(turn);
        message.setSenderEmpire(from);
        message.setRecipientEmpire(to);
        message.setBody(body);
        message.setShowSender(showSender);
        message.setDeliveredAt(delivered ? Instant.now() : null);
        return message;
    }

    private static NewsItem newsItem(Game game, GameTurn turn, NewsSource source, String body, ReviewStatus status) {
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(turn);
        item.setSource(source);
        item.setCategory(source == NewsSource.PLAYER ? NewsCategory.valueOf("PRESS") : NewsCategory.EDITORIAL);
        item.setBody(body);
        item.setReviewStatus(status);
        return item;
    }

    private List<String> tabLabels() {
        TabSheet tabs = $(TabSheet.class).single();
        return IntStream.range(0, tabs.getTabCount()).mapToObj(i -> tabs.getTabAt(i).getLabel()).toList();
    }

    private List<String> paragraphs() {
        return $(Paragraph.class).all().stream().filter(Paragraph::isVisible).map(Paragraph::getText).toList();
    }

    private boolean notFound(String path) {
        UI.getCurrent().navigate(path);
        return getCurrentView() instanceof HasErrorParameter<?>;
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
