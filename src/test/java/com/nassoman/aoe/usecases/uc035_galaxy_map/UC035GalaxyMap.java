package com.nassoman.aoe.usecases.uc035_galaxy_map;

import com.nassoman.aoe.galaxymap.GalaxyMap;
import com.nassoman.aoe.galaxymap.GalaxyMapPanel;
import com.nassoman.aoe.galaxymap.GalaxyMapService;
import com.nassoman.aoe.galaxymap.GmGalaxyMapView;
import com.nassoman.aoe.games.CreateGameResult;
import com.nassoman.aoe.games.GameAdminView;
import com.nassoman.aoe.games.GameCreationService;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.games.SetupCandidate;
import com.nassoman.aoe.model.communication.NewsCategory;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.galaxy.PlanetTemplate;
import com.nassoman.aoe.model.game.CargoShipment;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Fleet;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.PoliticalRelation;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.report.CombatParticipant;
import com.nassoman.aoe.model.report.CombatReport;
import com.nassoman.aoe.model.report.CombatStance;
import com.nassoman.aoe.model.report.SpyReport;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.model.user.Role;
import com.nassoman.aoe.model.waitinglist.WaitingListType;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.report.TurnReportView;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.galaxy.CargoTypeRepository;
import com.nassoman.aoe.repository.galaxy.PlanetDistanceRepository;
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
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.router.HasErrorParameter;
import com.vaadin.browserless.SpringBrowserlessTest;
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

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * UC-035: Player Views the Galaxy Map (spec/use-cases/use-case-035-galaxy-map.md).
 * <p>
 * Every player wishes for a different home planet, so Alpha is player 1 (Earth), Bravo player 2
 * and so on; Hydra is the game master. Later turns are copies of turn 0 ({@link #addTurn}), so
 * each test sets exactly what a report shows.
 */
@SpringBootTest
@WithMockUser(username = "Alpha", roles = "USER")
class UC035GalaxyMap extends SpringBrowserlessTest {

    @TestConfiguration
    static class MailConfiguration {
        @Bean
        @Primary
        RecordingMailer recordingMailer() {
            return new RecordingMailer();
        }
    }

    static final List<String> PLAYERS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel");

    @Autowired GalaxyMapService service;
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
    @Autowired NewsItemRepository news;
    @Autowired PlanetTemplateRepository templates;
    @Autowired PlanetDistanceRepository distances;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;

    int gameNumber;
    AppUser hydra;

    @BeforeEach
    void setUp() {
        cleanUp();
        hydra = users.save(account("Hydra"));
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
    void mainFlow_steps1to4_theMapOfTheLatestTurn() {
        GalaxyMap map = map(null);

        assertThat(map.turnNumber()).isZero();
        assertThat(map.viewer()).isEqualTo(1);
        assertThat(map.trueState()).isFalse();
        assertThat(map.planets()).hasSize(40);
        assertThat(map.planet(1)).satisfies(earth -> {
            assertThat(earth.name()).isEqualTo("Earth");
            assertThat(earth.owner()).isEqualTo(1);
            assertThat(earth.current()).isTrue();
            assertThat(earth.details().source()).isEqualTo("Your planet");
            assertThat(earth.details().workforce()).isEqualTo(240);
        });
        assertThat(map.planet(2).owner()).as("the start position of the rulebook").isEqualTo(2);
        assertThat(map.planet(17).owner()).as("neutral").isZero();
        assertThat(map.empires()).hasSize(8).filteredOn(GalaxyMap.Empire::own).singleElement()
                .satisfies(e -> assertThat(e.rulerName()).isEqualTo("Ruler 1"));
        assertThat(map.fleets()).as("own home fleets in orbit").extracting(GalaxyMap.Fleet::destination)
                .containsExactlyInAnyOrder(1, 9);
    }

    @Test
    void mainFlow_step1_theMapTabOfTheReport() {
        TabSheet tabs = openMapTab();

        assertThat(tabLabels(tabs)).containsExactly("Overview", "Map", "Planets", "Fleets", "GNP", "Galactic Media");
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();
        String svg = panel.canvas().drawing();
        assertThat(svg).contains("data-planet=\"1\" data-owner=\"1\"", "data-planet=\"17\" data-owner=\"0\"", ">Earth</text>");
        assertThat($(H3.class).all()).extracting(H3::getText).contains("Empires");
        assertThat(paragraphs()).contains("Select a planet to see what is known about it.");
    }

    @Test
    void mainFlow_steps5and6_layersCanBeSwitchedOff() {
        openMapTab();
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();

        assertThat($(Checkbox.class).all()).extracting(Checkbox::getLabel)
                .containsExactly("Fleets in transit", "Fleets in orbit", "Cargo", "Planet names");
        test($(Checkbox.class).withCaption("Cargo").single()).click();
        test($(Checkbox.class).withCaption("Planet names").single()).click();

        assertThat(panel.canvas().hasDrawingClass("hide-cargo")).isTrue();
        assertThat(panel.canvas().hasDrawingClass("hide-names")).isTrue();
        assertThat(panel.canvas().hasDrawingClass("hide-transit")).isFalse();
        test($(Checkbox.class).withCaption("Cargo").single()).click();
        assertThat(panel.canvas().hasDrawingClass("hide-cargo")).isFalse();
    }

    @Test
    void mainFlow_steps7and8_highlightOneEmpireFromTheLegend() {
        openMapTab();
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();
        NativeButton charlie = $(NativeButton.class).withClassName("galaxy-map-legend-entry").all().stream()
                .filter(b -> "3".equals(b.getElement().getAttribute("data-player"))).findFirst().orElseThrow();

        test(charlie).click();
        assertThat(panel.highlighted()).isEqualTo(3);
        assertThat(panel.canvas().hasDrawingClass("highlight")).isTrue();
        assertThat(panel.canvas().hasDrawingClass("highlight-3")).isTrue();
        assertThat(charlie.getElement().getAttribute("aria-pressed")).isEqualTo("true");

        test(charlie).click(); // a second click undoes it
        assertThat(panel.highlighted()).isNull();
        assertThat(panel.canvas().hasDrawingClass("highlight")).isFalse();
    }

    @Test
    void mainFlow_steps9and10_planetDetailsAndTheWayToThePlanetsTab() {
        TabSheet tabs = openMapTab();
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();

        panel.select(1);

        assertThat($(H3.class).all()).extracting(H3::getText).contains("1 Earth");
        assertThat(paragraphs()).contains("Seen in this turn.", "Your planet, turn 0:")
                .anyMatch(p -> p.startsWith("Ruler 1 (player 1, you): 15 FI, 4 TR, in orbit"));
        test($(Button.class).withText("Show in Planets tab").single()).click();
        assertThat(tabs.getSelectedTab().getLabel()).isEqualTo("Planets");

        panel.select(2);
        assertThat($(Button.class).withText("Show in Planets tab").all()).as("only for own planets").isEmpty();

        panel.select(null); // a click on empty space
        assertThat(panel.selected()).isNull();
        assertThat(paragraphs()).contains("Select a planet to see what is known about it.");
    }

    @Test
    void mainFlow_steps11to16_travelTimesFromTheSelectedPlanet() {
        openMapTab();
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();
        @SuppressWarnings("unchecked") RadioButtonGroup<Integer> reach = $(RadioButtonGroup.class).single();
        assertThat(reach.getLabel()).isEqualTo("Reach");
        assertThat(reach.isEnabled()).as("BR-12: only with a planet selected").isFalse();
        assertThat(panel.canvas().travelTurns()).isEmpty();

        panel.select(1); // step 11: badges
        assertThat(panel.canvas().travelTurns()).hasSize(39).doesNotContainKey(1)
                .containsEntry(9, 1).containsEntry(2, 2).containsEntry(8, 3).containsEntry(3, 4);

        // steps 12 and 13: the reach
        assertThat(reach.isEnabled()).isTrue();
        assertThat(reach.getValue()).isZero();
        assertThat(reach.getListDataView().getItems().map(i -> reach.getItemLabelGenerator().apply(i)).toList())
                .containsExactly("All", "1 turn", "up to 2 turns", "up to 3 turns");
        test(reach).selectItem("up to 2 turns");
        assertThat(panel.canvas().hasDrawingClass("reach-2")).isTrue();
        assertThat(panel.canvas().hasDrawingClass("reach-1")).isFalse();
        assertThat(panel.canvas().hasDrawingClass("reach-3")).isFalse();

        // step 15: the dashed line's label, here on the latest turn of a running game
        assertThat(panel.canvas().travelLabels()).containsEntry(2, "2 turns · arrives with turn 2")
                .containsEntry(9, "1 turn · arrives with turn 1").containsEntry(3, "4 turns · arrives with turn 4");

        // step 16: the list in the planet panel
        assertThat(panel.travelTimes().keySet()).containsExactly(1, 2, 3, 4);
        assertThat(panel.travelTimes().get(1)).extracting(GalaxyMap.Planet::number).containsExactly(9);
        assertThat(panel.travelTimes().get(2)).extracting(GalaxyMap.Planet::number)
                .containsExactly(2, 17, 18, 19, 20, 21, 22, 23, 24, 27, 39);
        assertThat(travelLines()).hasSize(4).first().asString().startsWith("1 turn: 9 ");
        assertThat(travelLines().get(1)).startsWith("2 turns: 2 ");

        panel.select(2);
        assertThat(reach.getValue()).as("BR-12: the reach stays").isEqualTo(2);
        assertThat(panel.canvas().hasDrawingClass("reach-2")).isTrue();
        assertThat(panel.canvas().travelTurns()).containsEntry(10, 1).doesNotContainKey(2);

        panel.select(null); // closing the panel removes the badges
        assertThat(panel.canvas().travelTurns()).isEmpty();
        assertThat(reach.isEnabled()).isFalse();
        assertThat(travelLines()).isEmpty();
    }

    @Test
    void mainFlow_steps17and18_anotherTurnKeepsTheMapOpen() {
        addTurn(1, game -> { });
        navigate("games/" + gameNumber + "/report", TurnReportView.class);
        TabSheet tabs = $(TabSheet.class).single();
        tabs.setSelectedIndex(1);

        @SuppressWarnings("unchecked") Select<Integer> select = $(Select.class).single();
        test(select).selectItem("Turn 0");

        assertThat($(TabSheet.class).single().getSelectedTab().getLabel()).isEqualTo("Map");
        assertThat($(GalaxyMapPanel.class).single().canvas().drawing()).contains("Galaxy map, turn 0");
    }

    // --- Alternative flows ------------------------------------------------------------------

    @Test
    @WithMockUser(username = "Medusa", roles = "USER")
    void af1_notAllowed_notFound() {
        assertThat(service.forPlayer(gameNumber, "Medusa", null, false)).isEmpty();
        assertThat(service.forPlayer(gameNumber, "Alpha", 1, false)).as("turn 1 is still open").isEmpty();
        assertThat(service.forGameMaster(gameNumber, "Medusa", null, null)).isEmpty();
        assertThat(service.forGameMaster(gameNumber, "Alpha", null, null)).as("a player is not the game master").isEmpty();
        assertThat(notFound("games/" + gameNumber + "/admin/map")).isTrue();
        assertThat(notFound("games/999/admin/map")).isTrue();
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void af1_gameMasterMapOfAnOpenTurn_notFound() {
        assertThat(notFound("games/" + gameNumber + "/admin/map/1")).isTrue();
    }

    @Test
    void af2_resignedEmpire_mapOnlyUpToItsLastTurn() {
        addTurn(1, game -> {
            Empire alpha = empire(game, 1);
            alpha.setStatus(EmpireStatus.RESIGNED);
            empires.save(alpha);
            empireStates.delete(empireStates.findByEmpireAndTurn(alpha, turn(game, 1)).orElseThrow());
        });

        assertThat(map(null).turnNumber()).as("the last turn taken part in").isZero();
        assertThat(map(null).turns()).containsExactly(0);
        assertThat(service.forPlayer(gameNumber, "Alpha", 1, false)).isEmpty();

        navigate("games/" + gameNumber + "/report/1", TurnReportView.class);
        assertThat(tabLabels($(TabSheet.class).single())).containsExactly("Galactic Media");
        navigate("games/" + gameNumber + "/report/0", TurnReportView.class);
        assertThat(tabLabels($(TabSheet.class).single())).contains("Map");
    }

    @Test
    void af3_endedGame_switchBetweenWhatIKnewAndTheFinalState() {
        addTurn(1, game -> {
            conquer(game, 1, 17, 3); // a conquest Alpha never heard of
            game.setStatus(GameStatus.ENDED);
            games.save(game);
        });

        GalaxyMap knew = map(1);
        assertThat(knew.finalTurn()).isTrue();
        assertThat(knew.trueState()).isFalse();
        assertThat(knew.planet(17).owner()).isZero();
        GalaxyMap truth = service.forPlayer(gameNumber, "Alpha", 1, true).orElseThrow();
        assertThat(truth.trueState()).isTrue();
        assertThat(truth.viewer()).isEqualTo(1);
        assertThat(truth.planet(17).owner()).isEqualTo(3);
        assertThat(map(0).finalTurn()).as("earlier turns only show what was known").isFalse();
        assertThat(service.forPlayer(gameNumber, "Alpha", 0, true).orElseThrow().trueState()).isFalse();

        openMapTab();
        @SuppressWarnings("unchecked") RadioButtonGroup<String> view = $(RadioButtonGroup.class).all().stream()
                .filter(g -> !g.hasClassName("galaxy-map-reach")).findFirst().orElseThrow();
        assertThat(view.getValue()).isEqualTo("Final state");
        assertThat($(GalaxyMapPanel.class).single().canvas().drawing()).contains("data-planet=\"17\" data-owner=\"3\"");
        test(view).selectItem("What I knew");
        assertThat($(GalaxyMapPanel.class).single().canvas().drawing()).contains("data-planet=\"17\" data-owner=\"0\"");
    }

    @Test
    void af4_planetNeverSeenSinceTheStart_paleWithItsStartingOwner() {
        addTurn(1, game -> { });

        GalaxyMap.Planet crab = map(1).planet(2);
        assertThat(crab.owner()).isEqualTo(2);
        assertThat(crab.lastSeen()).isZero();
        assertThat(crab.current()).isFalse();
        assertThat(crab.details()).isNull();
        assertThat(map(1).planet(1).current()).as("own planets are always current").isTrue();
        assertThat(svg(map(1))).contains("class=\"planet owned owner-2 stale\" data-planet=\"2\"");
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void af5_gameNotStarted() {
        int waiting = ((CreateGameResult.Created) gameCreation.createGame("Later", hydra.getId())).gameNumber();

        assertThat(service.gameMasterAccess(waiting, "Hydra")).isEqualTo(GalaxyMapService.GameMasterAccess.NOT_STARTED);
        navigate("games/" + waiting + "/admin/map", GmGalaxyMapView.class);
        assertThat(paragraphs()).contains("The map is available once the game has started.");
        assertThat($(GalaxyMapPanel.class).all()).isEmpty();
    }

    @Test
    @WithMockUser(username = "Hydra", roles = "USER")
    void af6_gameMasterSeesTheWholeGalaxyOrAsOnePlayer() {
        navigate("games/" + gameNumber + "/admin", GameAdminView.class);
        test($(Button.class).withText("Galaxy map").single()).click();
        assertThat(getCurrentView()).isInstanceOf(GmGalaxyMapView.class);

        GalaxyMap whole = service.forGameMaster(gameNumber, "Hydra", null, null).orElseThrow();
        assertThat(whole.trueState()).isTrue();
        assertThat(whole.viewer()).isZero();
        assertThat(whole.fleets()).extracting(GalaxyMap.Fleet::owner).as("every empire and the neutrals")
                .contains(0, 1, 2, 3, 4, 5, 6, 7, 8);

        @SuppressWarnings("unchecked") List<Select> selects = $(Select.class).all();
        @SuppressWarnings("unchecked") Select<Integer> view = selects.stream()
                .filter(s -> "View".equals(s.getLabel())).findFirst().orElseThrow();
        assertThat(view.getValue()).isZero();
        test(view).selectItem("As player 2 sees it (Ruler 2)");
        assertThat(paragraphs()).contains("Read-only: the map exactly as player 2 sees it.");
        GalaxyMap asBravo = service.forGameMaster(gameNumber, "Hydra", null, 2).orElseThrow();
        assertThat(asBravo).usingRecursiveComparison().ignoringFields("ordersTurn")
                .isEqualTo(service.forPlayer(gameNumber, "Bravo", null, false).orElseThrow());
        assertThat(asBravo.ordersTurn()).as("BR-13: no arrival turns on the game master's map").isNull();
        assertThat($(GalaxyMapPanel.class).single().canvas().drawing()).isEqualTo(svg(asBravo));
    }

    // --- Business rules ---------------------------------------------------------------------

    @Test
    void br01_onlyWhatTheReportsTold_conquestsFromTheGalacticMedia() {
        addTurn(1, game -> {
            conquer(game, 1, 17, 3);
            conquer(game, 1, 18, 4);
            conquer(game, 1, 19, 5);
            news.save(news(game, turn(game, 1), NewsCategory.OWNERSHIP_CHANGE, "Kalgourlie falls to Ruler 3.", ReviewStatus.PUBLISHED));
            news.save(news(game, turn(game, 1), NewsCategory.OWNERSHIP_CHANGE, "Draken falls to Ruler 4.", ReviewStatus.PENDING));
            news.save(news(game, turn(game, 1), NewsCategory.REVOLUTION,
                    "Revolution on Eastside! The planet breaks away from Ruler 3.", ReviewStatus.PUBLISHED));
        });

        GalaxyMap map = map(1);
        assertThat(map.planet(17).owner()).as("published news").isEqualTo(3);
        assertThat(map.planet(17).lastSeen()).isEqualTo(1);
        assertThat(map.planet(17).current()).isTrue();
        assertThat(map.planet(18).owner()).as("unpublished news is not known").isZero();
        assertThat(map.planet(19).owner()).as("nobody told Alpha").isZero();
        assertThat(map.planet(3).owner()).as("a revolution makes the planet neutral").isZero();
        assertThat(map.fleets()).as("no foreign fleets without a report").allMatch(f -> f.owner() == 1);
    }

    @Test
    void br02_lastSeen_spyReportsCountAsThePreviousTurn() {
        addTurn(1, game -> { });
        addTurn(2, game -> spies.save(spy(game, turn(game, 2), empire(game, 1), planet(game, 1, 18))));

        GalaxyMap.Planet draken = map(2).planet(18);
        assertThat(draken.lastSeen()).isEqualTo(1);
        assertThat(draken.current()).isFalse();
        assertThat(draken.details().source()).isEqualTo("Spy report");
        assertThat(draken.details().turn()).isEqualTo(1);
        assertThat(draken.details().workforce()).isEqualTo(180);
        assertThat(map(1).planet(18).details()).as("not yet spied in turn 1").isNull();
    }

    @Test
    void br03_foreignNamesOnlyFromReports() {
        addTurn(1, game -> {
            planet(game, 1, 18).setName("Dragon's Lair");
            planet(game, 1, 19).setName("Steel City");
            combats.save(combat(game, turn(game, 1), 18, null, empire(game, 1), empire(game, 1)));
        });

        assertThat(map(1).planet(18).name()).as("from the combat report").isEqualTo("Dragon's Lair");
        assertThat(map(1).planet(19).name()).as("no report showed it").isEqualTo("Rivet");
        assertThat(svg(map(1))).contains(">Dragon&#39;s Lair</text>");
    }

    @Test
    void br04_oneFixedColourPerPlayerNumber() throws IOException {
        String css = stylesheet();
        Set<String> colours = new HashSet<>();
        for (int player = 0; player <= 8; player++) {
            Matcher m = Pattern.compile("--owner-" + player + ":\\s*(#[0-9a-fA-F]{6});").matcher(css);
            assertThat(m.find()).as("colour of player " + player).isTrue();
            colours.add(m.group(1).toLowerCase());
            assertThat(css).contains(".galaxy-map .owner-" + player + " { --owner: var(--owner-" + player + ");");
        }
        assertThat(colours).as("nine different colours").hasSize(9);
        assertThat(svg(map(null))).contains("owner-1", "owner-8", "owner-0");
        assertThat(map(null).empires()).extracting(GalaxyMap.Empire::empireName).contains("Empire 1", "Empire 8");
    }

    @Test
    void br05_knownFleets_ownAlliedCombatSpiedAndCargo() {
        addTurn(1, game -> {
            GameTurn turn1 = turn(game, 1);
            ally(game, 1, 2);
            fleets.save(fleet(game, turn1, empire(game, 2), 2, 30, 5, 0, 2)); // below the threshold of 12
            fleets.save(fleet(game, turn1, empire(game, 1), 1, 20, 6, 1, 3)); // own, in transit
            CombatReport combat = combat(game, turn1, 26, null, empire(game, 4), empire(game, 1));
            combat.getParticipants().forEach(p -> {
                if (p.getEmpire() != null && p.getEmpire().getPlayerNumber() == 1) {
                    p.setFledToHomePlanet(3); // Alpha lost and fled
                }
            });
            combats.save(combat);
            spies.save(spy(game, turn1, empire(game, 1), planet(game, 0, 7)));
            CargoShipment shipment = new CargoShipment();
            shipment.setGame(game);
            shipment.setTurn(turn1);
            shipment.setCargoType(cargoTypes.findById("C5").orElseThrow());
            shipment.setShipCount(2);
            shipment.setOriginPlanet(5);
            shipment.setDestinationPlanet(13);
            shipment.setTurnsRemaining(1);
            cargo.save(shipment);
        });

        GalaxyMap map = map(1);
        assertThat(map.fleets()).anySatisfy(f -> assertThat(f).isEqualTo(
                new GalaxyMap.Fleet(1, 1, 20, 3, f.turns(), 6, 1, GalaxyMap.Source.OWN)));
        assertThat(map.fleets()).filteredOn(f -> f.source() == GalaxyMap.Source.ALLY)
                .as("15 FI at Crab reach the threshold of 12; 10 FI at Outpost and 5 FI to planet 30 do not")
                .extracting(GalaxyMap.Fleet::destination).contains(2).doesNotContain(10, 30);
        assertThat(map.fleets()).filteredOn(f -> f.source() == GalaxyMap.Source.COMBAT)
                .as("the winner left in orbit; the fled ships are not drawn").singleElement()
                .satisfies(f -> {
                    assertThat(f.owner()).isEqualTo(4);
                    assertThat(f.destination()).isEqualTo(26);
                    assertThat(f.fighters()).isEqualTo(6);
                });
        assertThat(map.planet(26).notes()).containsExactly("Ruler 1: 3 FI fled to their home planet");
        assertThat(map.fleets()).filteredOn(f -> f.source() == GalaxyMap.Source.SPIED).singleElement()
                .satisfies(f -> {
                    assertThat(f.owner()).isEqualTo(7);
                    assertThat(f.destination()).isEqualTo(7);
                    assertThat(f.fighters()).isEqualTo(15);
                });
        assertThat(map.cargo()).singleElement().satisfies(c -> {
            assertThat(c.type()).isEqualTo("C5");
            assertThat(c.origin()).isEqualTo(5);
        });
        assertThat(map(0).fleets()).as("fleets of turn 1 are not in turn 0")
                .noneMatch(f -> f.destination() == 20 || f.owner() == 4);
        assertThat(svg(map)).contains("15/10 spied", "route cargo", "C5×2 D");
    }

    @Test
    void br06_blankCanvas_planetsAtTheirMapPositions() {
        GalaxyMap map = map(null);

        for (PlanetTemplate template : templates.findAllByOrderByPlanetNumber()) {
            assertThat(map.planet(template.getPlanetNumber()))
                    .satisfies(p -> assertThat(List.of(p.x(), p.y())).containsExactly(template.getMapX(), template.getMapY()));
        }
        String svg = svg(map);
        assertThat(svg).doesNotContain("<image", "ashesmapgross", "url(");
        assertThat(svg).contains("<circle class=\"planet-body\" cx=\"502\" cy=\"134\""); // Earth
    }

    @Test
    void br07_theMapOfAnEvaluatedTurnNeverChanges() {
        long before = planetStates.count() + empireStates.count() + fleets.count() + news.count();
        GalaxyMap first = map(0);

        openMapTab();
        addTurn(1, game -> conquer(game, 1, 17, 1));

        GalaxyMap again = map(0);
        assertThat(again.planets()).isEqualTo(first.planets());
        assertThat(again.fleets()).isEqualTo(first.fleets());
        assertThat(again.cargo()).isEqualTo(first.cargo());
        assertThat(again.empires()).isEqualTo(first.empires());
        assertThat(again.turns()).as("only the turns to choose from grow").containsExactly(0, 1);
        assertThat(planetStates.count() + empireStates.count() + fleets.count() + news.count())
                .isEqualTo(before + 40 + 8 + fleetsOfTurnZero());
    }

    @Test
    void br08_wholeGalaxyIsTheTrueState() {
        addTurn(1, game -> {
            conquer(game, 1, 17, 3);
            planet(game, 1, 17).setName("Charlie's Gate");
        });

        GalaxyMap whole = service.forGameMaster(gameNumber, "Hydra", 1, null).orElseThrow();
        assertThat(whole.planet(17).owner()).isEqualTo(3);
        assertThat(whole.planet(17).name()).isEqualTo("Charlie's Gate");
        assertThat(whole.planets()).allMatch(GalaxyMap.Planet::current);
        assertThat(whole.planet(2).details().source()).isEqualTo("Game state");
        assertThat(service.forGameMaster(gameNumber, "Hydra", 1, 1).orElseThrow())
                .usingRecursiveComparison().ignoringFields("ordersTurn").isEqualTo(map(1));
    }

    @Test
    void br10_travelTimesFromTheDistanceTable() {
        addTurn(1, game -> conquer(game, 1, 17, 3));

        Map<Integer, Integer> table = new HashMap<>();
        distances.findAll().forEach(d -> table.put(d.getFromPlanet() * 100 + d.getToPlanet(), d.getTurns()));
        assertThat(table).hasSize(40 * 39);
        for (GalaxyMap map : List.of(map(0), map(1), service.forGameMaster(gameNumber, "Hydra", 1, null).orElseThrow(),
                service.forGameMaster(gameNumber, "Hydra", 1, 4).orElseThrow())) {
            assertThat(map.travel()).as("the same on every map, in every turn and view").isEqualTo(table);
        }
        assertThat(map(1).travelTurns(1, 9)).isEqualTo(1);
        assertThat(map(1).travelTurns(1, 3)).isEqualTo(4);
        assertThat(table.values()).allMatch(t -> t >= 1 && t <= 4);
    }

    @Test
    void br11_badgesShowTheNumberInNeutralColours() throws IOException {
        String svg = svg(map(null));
        assertThat(Pattern.compile("<g class=\"travel-badge owned owner-\\d\" data-badge=\"\\d+\">").matcher(svg).results())
                .as("one badge per planet, filled in for the planet selected").hasSize(40);
        assertThat(svg).contains("<g class=\"travel-badge owned owner-1\" data-badge=\"1\">", "<g class=\"travel-line\"></g>");
        String css = stylesheet();
        String badges = css.substring(css.indexOf(".galaxy-map-svg .travel-badge {"), css.indexOf(".galaxy-map-svg .travel-path {"));
        assertThat(badges).contains(".travel-badge.travel-1 circle", ".travel-badge.travel-2 circle",
                ".travel-badge:is(.travel-3, .travel-4) circle").doesNotContain("--owner");
    }

    @Test
    void br12_reachWorksTogetherWithTheHighlight() throws IOException {
        openMapTab();
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();
        panel.select(1);
        @SuppressWarnings("unchecked") RadioButtonGroup<Integer> reach = $(RadioButtonGroup.class).single();
        test(reach).selectItem("1 turn");
        panel.highlight(3);

        assertThat(panel.canvas().hasDrawingClass("reach-1")).isTrue();
        assertThat(panel.canvas().hasDrawingClass("highlight-3")).isTrue();
        assertThat(stylesheet()).contains(".galaxy-map-drawing.reach-1 .galaxy-map-svg.travel-on :is(.travel-2, .travel-3, .travel-4)",
                ".galaxy-map-drawing.reach-3 .galaxy-map-svg.travel-on .travel-4");
        test(reach).selectItem("All");
        assertThat(IntStream.rangeClosed(1, 3).mapToObj(r -> panel.canvas().hasDrawingClass("reach-" + r))).containsOnly(false);
    }

    @Test
    void br13_arrivalTurnOnlyOnTheLatestTurnOfARunningGame() {
        addTurn(1, game -> { });

        assertThat(map(1).ordersTurn()).isEqualTo(2);
        assertThat(map(1).arrival(1, 2)).as("T + 1 + distance").isEqualTo(3);
        assertThat(map(0).ordersTurn()).as("an earlier turn").isNull();
        assertThat(map(0).arrival(1, 2)).isNull();
        assertThat(service.forGameMaster(gameNumber, "Hydra", 1, null).orElseThrow().ordersTurn()).isNull();
        assertThat(service.forGameMaster(gameNumber, "Hydra", 1, 1).orElseThrow().ordersTurn()).isNull();

        navigate("games/" + gameNumber + "/report/0", TurnReportView.class);
        $(TabSheet.class).single().setSelectedIndex(1);
        GalaxyMapPanel panel = $(GalaxyMapPanel.class).single();
        panel.select(1);
        assertThat(panel.canvas().travelLabels()).containsEntry(2, "2 turns").containsEntry(9, "1 turn");

        inGame(game -> {
            game.setStatus(GameStatus.ENDED);
            games.save(game);
        });
        assertThat(map(1).ordersTurn()).as("an ended game").isNull();
        assertThat(service.forPlayer(gameNumber, "Alpha", 1, true).orElseThrow().ordersTurn()).isNull();
    }

    // --- Helpers ----------------------------------------------------------------------------

    private GalaxyMap map(Integer turn) {
        return service.forPlayer(gameNumber, "Alpha", turn, false).orElseThrow();
    }

    private static String svg(GalaxyMap map) {
        return com.nassoman.aoe.galaxymap.GalaxyMapSvg.render(map);
    }

    private TabSheet openMapTab() {
        navigate("games/" + gameNumber + "/report", TurnReportView.class);
        TabSheet tabs = $(TabSheet.class).single();
        tabs.setSelectedIndex(1);
        return tabs;
    }

    /**
     * Turn {@code number} as if evaluated, a copy of turn 0 (planets, empires, relations and
     * fleets), changed by {@code change}; the following turn is opened.
     */
    private void addTurn(int number, Consumer<Game> change) {
        inGame(game -> {
            GameTurn turn0 = turn(game, 0);
            GameTurn turn = turns.findByGameAndTurnNumber(game, number).orElseGet(() -> {
                GameTurn created = new GameTurn();
                created.setGame(game);
                created.setTurnNumber(number);
                created.setDeadline(Instant.now());
                created.setOpenedAt(Instant.now());
                return created;
            });
            turn.setStatus(TurnStatus.EVALUATED);
            turn.setEvaluatedAt(Instant.now());
            turns.save(turn);
            GameTurn next = new GameTurn();
            next.setGame(game);
            next.setTurnNumber(number + 1);
            next.setStatus(TurnStatus.OPEN);
            next.setDeadline(Instant.now().plus(14, ChronoUnit.DAYS));
            next.setOpenedAt(Instant.now());
            turns.save(next);
            game.setCurrentTurnNumber(number);
            games.save(game);
            for (EmpireTurnState old : empireStates.findByTurn(turn0)) {
                EmpireTurnState copy = new EmpireTurnState();
                copy.setEmpire(old.getEmpire());
                copy.setTurn(turn);
                copy.setRulerName(old.getRulerName());
                copy.setEmpireName(old.getEmpireName());
                copy.setHomePlanetNumber(old.getHomePlanetNumber());
                copy.setFighterMorale(100);
                copy.setTransporterMorale(100);
                empireStates.save(copy);
            }
            for (PlanetTurnState old : planetStates.findByTurnOrderByPlanetNumber(turn0)) {
                PlanetTurnState copy = new PlanetTurnState();
                copy.setGame(game);
                copy.setTurn(turn);
                copy.setPlanetNumber(old.getPlanetNumber());
                copy.setOwner(old.getOwner());
                copy.setName(old.getName());
                copy.setWorkforce(old.getWorkforce());
                copy.setProductionRate(old.getProductionRate());
                copy.setMorale(old.getMorale());
                copy.setPdu(old.getPdu());
                copy.setGip(old.getGip());
                copy.setGipHighWater(old.getGipHighWater());
                copy.setHomeDefense(old.getHomeDefense());
                copy.setNeutralStrategy(old.getNeutralStrategy());
                planetStates.save(copy);
            }
            for (PoliticalRelation old : relations.findByTurn(turn0)) {
                PoliticalRelation copy = new PoliticalRelation();
                copy.setGame(game);
                copy.setTurn(turn);
                copy.setFromEmpire(old.getFromEmpire());
                copy.setToEmpire(old.getToEmpire());
                copy.setDeclaredValue(old.getDeclaredValue());
                relations.save(copy);
            }
            for (Fleet old : fleets.findByTurn(turn0)) {
                fleets.save(fleet(game, turn, old.getOwner(), old.getOriginPlanet(), old.getDestinationPlanet(),
                        old.getFighters(), old.getTransporters(), old.getTurnsRemaining()));
            }
            change.accept(game);
        });
    }

    private long fleetsOfTurnZero() {
        return new TransactionTemplate(transactionManager).execute(s ->
                (long) fleets.findByTurn(turn(games.findByGameNumber(gameNumber).orElseThrow(), 0)).size());
    }

    /** The planet belongs to the player in that turn (a neutral planet has a strategy, an owned one none). */
    private void conquer(Game game, int turn, int number, int player) {
        PlanetTurnState planet = planet(game, turn, number);
        planet.setOwner(empire(game, player));
        planet.setNeutralStrategy(null);
    }

    /** Planet state of a turn; changes are saved with the surrounding transaction. */
    private PlanetTurnState planet(Game game, int turn, int number) {
        return planetStates.findByTurnAndPlanetNumber(turn(game, turn), number).orElseThrow();
    }

    private void ally(Game game, int a, int b) {
        GameTurn turn1 = turn(game, 1);
        for (int[] pair : new int[][] {{a, b}, {b, a}}) {
            relations.findByTurnAndFromEmpireAndToEmpire(turn1, empire(game, pair[0]), empire(game, pair[1]))
                    .ifPresent(r -> {
                        r.setDeclaredValue(2);
                        relations.save(r);
                    });
        }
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

    private static Fleet fleet(Game game, GameTurn turn, Empire owner, int origin, int destination, int fighters,
                               int transporters, int turnsRemaining) {
        Fleet fleet = new Fleet();
        fleet.setGame(game);
        fleet.setTurn(turn);
        fleet.setOwner(owner);
        fleet.setOriginPlanet(origin);
        fleet.setDestinationPlanet(destination);
        fleet.setFighters(fighters);
        fleet.setTransporters(transporters);
        fleet.setTurnsRemaining(turnsRemaining);
        return fleet;
    }

    /** A combat at a planet; the defender holds the orbit, the attacker loses half its fighters. */
    private static CombatReport combat(Game game, GameTurn turn, int planet, Empire owner, Empire defender, Empire attacker) {
        CombatReport report = new CombatReport();
        report.setGame(game);
        report.setTurn(turn);
        report.setPlanetNumber(planet);
        report.setOwner(owner);
        report.setPdu(4);
        report.addCombatParticipant(participant(defender, CombatStance.DEFENDS, 12));
        if (attacker != defender) {
            report.addCombatParticipant(participant(attacker, CombatStance.ATTACKS, 6));
        }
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

    private static SpyReport spy(Game game, GameTurn turn, Empire empire, PlanetTurnState snapshot) {
        SpyReport spy = new SpyReport();
        spy.setGame(game);
        spy.setTurn(turn);
        spy.setEmpire(empire);
        spy.setPlanetNumber(snapshot.getPlanetNumber());
        spy.setSnapshot(snapshot);
        return spy;
    }

    private static NewsItem news(Game game, GameTurn turn, NewsCategory category, String body, ReviewStatus status) {
        NewsItem item = new NewsItem();
        item.setGame(game);
        item.setTurn(turn);
        item.setSource(NewsSource.SYSTEM);
        item.setCategory(category);
        item.setBody(body);
        item.setReviewStatus(status);
        return item;
    }

    private static String stylesheet() throws IOException {
        try (InputStream in = UC035GalaxyMap.class.getResourceAsStream("/META-INF/resources/styles.css")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> tabLabels(TabSheet tabs) {
        return IntStream.range(0, tabs.getTabCount()).mapToObj(i -> tabs.getTabAt(i).getLabel()).toList();
    }

    private List<String> travelLines() {
        return $(Paragraph.class).all().stream().filter(p -> p.getParent().map(d -> d.hasClassName("galaxy-map-details-travel")).orElse(false))
                .map(p -> p.getElement().getTextRecursively()).toList();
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
