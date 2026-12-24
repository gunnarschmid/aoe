package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.model.user.AppUser;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import com.nassoman.aoe.repository.orders.OrderSheetRepository;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * UC-007: the game master's view of all empires of a game, with what players don't see of
 * each other.
 */
@Service
public class GameEmpiresService {

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final PlanetTurnStateRepository planets;
    private final OrderSheetRepository sheets;
    private final GnpEntryRepository gnp;

    public GameEmpiresService(GameRepository games, GameTurnRepository turns, EmpireRepository empires,
                              EmpireTurnStateRepository empireStates, PlanetTurnStateRepository planets,
                              OrderSheetRepository sheets, GnpEntryRepository gnp) {
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.planets = planets;
        this.sheets = sheets;
        this.gnp = gnp;
    }

    /**
     * Main Flow steps 1–2, by player number. Empty for anyone but the game's own game master
     * (AF-1, BR-01) and for a game that has not started (BR-03).
     */
    @Transactional(readOnly = true)
    public Optional<Map<Integer, EmpireStanding>> standings(int gameNumber, String username) {
        Optional<Game> found = gameOf(gameNumber, username);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Game game = found.get();
        Optional<GameTurn> latest = turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED);
        Optional<GameTurn> current = turns.findTopByGameOrderByTurnNumberDesc(game).filter(t -> t.getStatus() != TurnStatus.EVALUATED);
        Map<Long, Integer> positions = latest.map(t -> gnp.findByTurnOrderByGnpPosition(t).stream()
                .collect(java.util.stream.Collectors.toMap(e -> e.getEmpire().getId(), GnpEntry::getGnpPosition)))
                .orElse(Map.of());
        Map<Integer, EmpireStanding> rows = new java.util.LinkedHashMap<>();
        for (Empire empire : empires.findByGameOrderByPlayerNumber(game)) {
            Optional<OrderSheet> sheet = current.flatMap(t -> sheets.findByEmpireAndTurn(empire, t));
            String empireName = latest.flatMap(t -> empireStates.findByEmpireAndTurn(empire, t))
                    .map(EmpireTurnState::getEmpireName).orElse("");
            AppUser user = empire.getUser();
            rows.put(empire.getPlayerNumber(), new EmpireStanding(empire.getPlayerNumber(), empireName,
                    user == null ? null : user.displayEmail(), sheet.map(OrderSheet::getStatus).orElse(null),
                    sheet.map(OrderSheet::getSubmittedAt).orElse(null),
                    latest.map(t -> (int) planets.countByTurnAndOwner(t, empire)).orElse(0), positions.get(empire.getId())));
        }
        return Optional.of(rows);
    }

    /** Whether the user may open the empires of this game (AF-1, BR-01, BR-03). */
    @Transactional(readOnly = true)
    public boolean mayView(int gameNumber, String username) {
        return gameOf(gameNumber, username).isPresent();
    }

    private Optional<Game> gameOf(int gameNumber, String username) {
        return games.findByGameNumber(gameNumber)
                .filter(g -> g.getStatus() == GameStatus.ACTIVE || g.getStatus() == GameStatus.ENDED)
                .filter(g -> username != null && g.getGameMaster().getUsernameKey().equals(AppUser.usernameKey(username)));
    }

    /** UC-007 Main Flow step 3: the seats to choose from, for the detail page. */
    @Transactional(readOnly = true)
    public List<Integer> playerNumbers(int gameNumber, String username) {
        return gameOf(gameNumber, username).map(g -> empires.findByGameOrderByPlayerNumber(g).stream()
                .map(Empire::getPlayerNumber).toList()).orElse(List.of());
    }
}
