package com.nassoman.aoe.fame;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.games.GameSetupService;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.model.report.HallOfFameEntry;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.report.HallOfFameEntryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * UC-023 UI Surface: the Hall of Fame of all games and the final standings of one game.
 * Both are open to every logged-in user.
 */
@Service
public class HallOfFameService {

    private final HallOfFameEntryRepository entries;
    private final GameRepository games;
    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final GameSetupService setup;

    public HallOfFameService(HallOfFameEntryRepository entries, GameRepository games, GameTurnRepository turns,
                             EmpireRepository empires, EmpireTurnStateRepository empireStates, GameSetupService setup) {
        this.entries = entries;
        this.games = games;
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.setup = setup;
    }

    /** All players of all games, best final GNP first (1 is best), then by rank and game. */
    @Transactional(readOnly = true)
    public List<FameEntry> hallOfFame() {
        return entries.findAllByOrderByFinalGnp().stream().map(this::entry)
                .sorted(Comparator.comparing(FameEntry::finalGnp).thenComparingInt(FameEntry::finalRank)
                        .thenComparingInt(FameEntry::gameNumber))
                .toList();
    }

    /** Empty unless the game has ended. */
    @Transactional(readOnly = true)
    public Optional<GameStandings> standings(int gameNumber) {
        return games.findByGameNumber(gameNumber).filter(g -> g.getStatus() == GameStatus.ENDED).map(game ->
                new GameStandings(game.getGameNumber(), game.getName(), setup.result(game),
                        lastEvaluated(game).map(GameTurn::getTurnNumber).orElse(0), game.getEndedAt(),
                        entries.findByGameOrderByFinalRank(game).stream().map(this::entry).toList(),
                        game.getEndMessage()));
    }

    /** Whether the game has final standings to link to. */
    @Transactional(readOnly = true)
    public boolean hasEnded(int gameNumber) {
        return games.findByGameNumber(gameNumber).filter(g -> g.getStatus() == GameStatus.ENDED).isPresent();
    }

    /** UC-003 UI Surface: when and why the game master ended the game; empty for any other game. */
    @Transactional(readOnly = true)
    public Optional<GmEnd> gmEnd(int gameNumber) {
        return games.findByGameNumber(gameNumber)
                .filter(g -> g.getStatus() == GameStatus.ENDED && g.getEndMessage() != null)
                .map(g -> new GmEnd(g.getEndedAt(), g.getEndMessage()));
    }

    public record GmEnd(Instant endedAt, String message) implements Serializable {
    }

    private FameEntry entry(HallOfFameEntry e) {
        Game game = e.getGame();
        Optional<Empire> empire = empires.findByGameAndUser(game, e.getUser());
        // the names of the empire's last turn in the game
        Optional<EmpireTurnState> last = empire.flatMap(em -> turns.findByGameOrderByTurnNumber(game).reversed().stream()
                .map(t -> empireStates.findByEmpireAndTurn(em, t)).flatMap(Optional::stream).findFirst());
        String ruler = last.map(EmpireTurnState::getRulerName)
                .orElse(empire.map(em -> Texts.t("fame.rulerN", em.getPlayerNumber())).orElse(""));
        return new FameEntry(e.getFinalRank(), e.getUser().displayName(), ruler,
                last.map(EmpireTurnState::getEmpireName).orElse(""), game.getGameNumber(), game.getName(),
                e.getFinalGnp(), e.getVictoryType());
    }

    private Optional<GameTurn> lastEvaluated(Game game) {
        return turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED);
    }
}
