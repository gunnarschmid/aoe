package com.nassoman.aoe.evaluation;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EndReason;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.report.GnpEntry;
import com.nassoman.aoe.model.report.HallOfFameEntry;
import com.nassoman.aoe.repository.report.GnpEntryRepository;
import com.nassoman.aoe.repository.report.HallOfFameEntryRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The final standings of a game and its Hall of Fame entries (UC-023 AF-4), for a regular end
 * and for one by the game master (UC-003 "End with result").
 */
@Component
public class FinalStandings {

    private final GnpEntryRepository gnpEntries;
    private final HallOfFameEntryRepository hallOfFame;

    FinalStandings(GnpEntryRepository gnpEntries, HallOfFameEntryRepository hallOfFame) {
        this.gnpEntries = gnpEntries;
        this.hallOfFame = hallOfFame;
    }

    /** Empires still in the game by GNP (lower is better), then by player number. */
    public static List<GnpEntry> standing(List<GnpEntry> table) {
        return table.stream().filter(e -> e.getEmpire().getStatus() != EmpireStatus.ELIMINATED)
                .sorted(Comparator.comparing(GnpEntry::getGnp).thenComparingInt(e -> e.getEmpire().getPlayerNumber()))
                .toList();
    }

    /**
     * Ranks the empires (the winner first, then the standing, then the others by number),
     * stores a Hall of Fame entry for every player and returns "1. Ruler 3 (GNP 2.5), 2. …".
     */
    public String record(Game game, EndReason reason, Empire winner, List<GnpEntry> standing, Collection<Empire> all,
                         Function<Empire, String> ruler) {
        List<Empire> ranking = new ArrayList<>();
        if (winner != null) {
            ranking.add(winner);
        }
        standing.stream().map(GnpEntry::getEmpire).filter(e -> !same(e, winner)).forEach(ranking::add);
        all.stream().filter(e -> ranking.stream().noneMatch(r -> same(r, e)))
                .sorted(Comparator.comparingInt(Empire::getPlayerNumber)).forEach(ranking::add);

        StringBuilder text = new StringBuilder();
        for (int rank = 1; rank <= ranking.size(); rank++) {
            Empire empire = ranking.get(rank - 1);
            Optional<GnpEntry> last = gnpEntries.findTopByEmpireOrderByTurnTurnNumberDesc(empire);
            text.append(rank == 1 ? "" : ", ").append(rank).append(". ").append(ruler.apply(empire));
            last.ifPresent(e -> text.append(" (GNP ").append(e.getGnp().stripTrailingZeros().toPlainString()).append(")"));
            if (empire.getUser() != null && last.isPresent()) {
                HallOfFameEntry entry = new HallOfFameEntry();
                entry.setUser(empire.getUser());
                entry.setGame(game);
                entry.setFinalRank(rank);
                entry.setFinalGnp(last.get().getGnp());
                entry.setVictoryType(same(empire, winner) ? reason : null);
                hallOfFame.save(entry);
            }
        }
        return text.toString();
    }

    /** For the log: "Ruler 3 (player 3, alice)", or "(player 3, bot builder)" for a bot; "nobody" without a winner. */
    public static String describe(Empire winner, String ruler) {
        if (winner == null) {
            return "nobody";
        }
        String player = winner.getBotType() != null ? "bot " + winner.getBotType()
                : winner.getUser() != null ? winner.getUser().getUsername() : "no account";
        return ruler + " (player " + winner.getPlayerNumber() + ", " + player + ")";
    }

    private static boolean same(Empire a, Empire b) {
        return a == null ? b == null : b != null && Objects.equals(a.getId(), b.getId());
    }
}
