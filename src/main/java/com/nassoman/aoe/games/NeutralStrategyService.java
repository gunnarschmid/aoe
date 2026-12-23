package com.nassoman.aoe.games;

import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameStatus;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.game.PlanetTurnState;
import com.nassoman.aoe.model.game.TurnStatus;
import com.nassoman.aoe.neutral.NeutralStrategies;
import com.nassoman.aoe.repository.game.GameRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import com.nassoman.aoe.repository.game.PlanetTurnStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;

/**
 * UC-026: the game master changes the behaviour of the neutral planets of a running game.
 * The choice at the start is part of the set-up (UC-011, {@link TurnZero}).
 */
@Service
public class NeutralStrategyService {

    public static final String APPLIES_NEXT = "The new behaviour applies from the next evaluation.";
    static final String SAVED = "Neutral planets: %s. " + APPLIES_NEXT;
    static final String UNKNOWN = "There is no such strategy.";
    static final String EVALUATING = "The turn is being evaluated. Try again when it has finished.";
    public static final String EVALUATING_HINT = "Available again when the evaluation has finished.";

    private final GameRepository games;
    private final GameTurnRepository turns;
    private final PlanetTurnStateRepository planets;
    private final NeutralStrategies strategies;
    private final GameSetupService setup;
    private final Clock clock;

    public NeutralStrategyService(GameRepository games, GameTurnRepository turns, PlanetTurnStateRepository planets,
                                  NeutralStrategies strategies, GameSetupService setup, Optional<Clock> clock) {
        this.games = games;
        this.turns = turns;
        this.planets = planets;
        this.strategies = strategies;
        this.setup = setup;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    /** Main Flow step 5, for the game master and the admin of a started game. */
    @Transactional(readOnly = true)
    public Optional<NeutralSetting> setting(int gameNumber, String username, boolean admin) {
        return setup.role(gameNumber, username, admin).flatMap(role -> games.findByGameNumber(gameNumber)
                .filter(g -> g.getStatus() != GameStatus.SETUP)
                .map(game -> {
                    boolean evaluating = evaluating(game);
                    List<NeutralSetting.Draw> draws = NeutralStrategies.RANDOM.equals(game.getNeutralStrategy())
                            ? snapshot(game).map(this::neutral).orElse(List.of()).stream()
                                    .map(p -> new NeutralSetting.Draw(p.getPlanetNumber(), p.getName(),
                                            strategies.label(p.getNeutralStrategy())))
                                    .toList()
                            : List.of();
                    return new NeutralSetting(game.getNeutralStrategy(), strategies.label(game.getNeutralStrategy()),
                            role.canChange() && game.getStatus() == GameStatus.ACTIVE && !evaluating, evaluating, draws);
                }));
    }

    /**
     * Main Flow steps 2–4 and AF-1. The neutral planets of the last evaluated turn get the new
     * strategy; the next evaluation copies them into its turn (BR-06). For RANDOM every planet
     * draws again (AF-1 step 3), from a source seeded by the game, the open turn and the time
     * of the change, so a repeated change draws anew.
     */
    @Transactional
    public Result change(int gameNumber, String username, String option) {
        Optional<Game> game = setup.role(gameNumber, username, false).filter(GameRole::canChange)
                .flatMap(r -> games.findByGameNumber(gameNumber)).filter(g -> g.getStatus() == GameStatus.ACTIVE);
        if (game.isEmpty()) {
            return new Result.NotFound();
        }
        if (option == null || !strategies.isOption(option)) {
            return new Result.Rejected(UNKNOWN);
        }
        if (evaluating(game.get())) {
            return new Result.Rejected(EVALUATING); // AF-2
        }
        Game g = game.get();
        g.setNeutralStrategy(option);
        games.save(g);
        long openSeed = turns.findTopByGameOrderByTurnNumberDesc(g).map(GameTurn::getRandomSeed).orElse(0L);
        Random random = new Random(Objects.hash(g.getRandomSeed(), openSeed, clock.millis()));
        snapshot(g).map(this::neutral).orElse(List.of()).forEach(planet -> {
            planet.setNeutralStrategy(strategies.forPlanet(option, random)); // BR-02, BR-03
            planets.save(planet);
        });
        return new Result.Done(SAVED.formatted(strategies.label(option)));
    }

    private boolean evaluating(Game game) {
        return turns.findTopByGameOrderByTurnNumberDesc(game).map(t -> t.getStatus() == TurnStatus.EVALUATING).orElse(false);
    }

    /** The turn the next evaluation starts from. */
    private Optional<GameTurn> snapshot(Game game) {
        return turns.findTopByGameAndStatusOrderByTurnNumberDesc(game, TurnStatus.EVALUATED);
    }

    private List<PlanetTurnState> neutral(GameTurn turn) {
        return planets.findByTurnAndOwnerIsNullOrderByPlanetNumber(turn);
    }

    public sealed interface Result extends java.io.Serializable {

        record Done(String message) implements Result {
        }

        record Rejected(String message) implements Result {
        }

        record NotFound() implements Result {
        }
    }
}
