package com.nassoman.aoe.bots;

import com.nassoman.aoe.report.TurnReport;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * What a bot believes about every planet (UC-034 BR-02): the rulebook's start position, updated
 * with what its own reports showed: combats, spy reports, ownership news and its own planets.
 * Nothing else goes in.
 */
final class Knowledge {

    /** Owner 0 is the neutral side. */
    record Seen(int owner, int pdu, int fighters, int morale, int turn) {
    }

    private static final String NEUTRAL = "neutral";

    private final Map<Integer, Seen> planets = new HashMap<>();
    /** Player number → the last turn they attacked one of the bot's planets or fleets. */
    private final Map<Integer, Integer> attackedBy = new HashMap<>();
    private final List<Integer> lostPlanets = new ArrayList<>();
    private final List<Integer> wonPlanets = new ArrayList<>();
    private final Map<Integer, Integer> threatened = new HashMap<>();

    static Knowledge of(BotTurn turn) {
        Knowledge known = new Knowledge();
        turn.rulebook().values().forEach(p -> known.planets.put(p.number(), new Seen(
                p.initialOwner() == null ? 0 : p.initialOwner(), p.pdu(), p.fighters(), p.home() ? 150 : 100, 0)));
        List<TurnReport> reports = new ArrayList<>(turn.history());
        reports.add(turn.report());
        Map<String, Integer> planetNumbers = planetNumbers(turn);
        for (TurnReport report : reports) {
            known.read(report, planetNumbers, report == turn.report());
        }
        return known;
    }

    private static Map<String, Integer> planetNumbers(BotTurn turn) {
        Map<String, Integer> numbers = new HashMap<>();
        turn.rulebook().values().forEach(p -> numbers.put(p.name().toLowerCase(Locale.ROOT), p.number()));
        turn.sheet().special().planets().forEach(p -> numbers.put(p.name().toLowerCase(Locale.ROOT), p.number()));
        return numbers;
    }

    private void read(TurnReport report, Map<String, Integer> planetNumbers, boolean latest) {
        Map<String, Integer> players = new HashMap<>();
        report.relations().forEach(r -> players.put(r.rulerName().toLowerCase(Locale.ROOT), r.playerNumber()));
        players.put(NEUTRAL, 0);
        int me = report.playerNumber();
        int turn = report.turnNumber();

        for (TurnReport.Planet spied : report.spyReports()) { // the planet as it was in the previous turn
            planets.put(spied.number(), new Seen(owner(players, spied.owner()), spied.pdu(), spied.fighters(),
                    spied.morale(), Math.max(0, turn - 1)));
        }
        for (TurnReport.News news : report.news()) { // "(planet) falls to (ruler)"
            int at = news.body().indexOf(" falls to ");
            if (at > 0) {
                Integer planet = planetNumbers.get(news.body().substring(0, at).strip().toLowerCase(Locale.ROOT));
                Integer owner = players.get(stripDot(news.body().substring(at + " falls to ".length())).toLowerCase(Locale.ROOT));
                if (planet != null && owner != null) {
                    Seen old = planets.get(planet);
                    planets.put(planet, new Seen(owner, old.pdu() / 2, old.fighters(), 50, turn));
                }
            }
        }
        for (TurnReport.Combat combat : report.combats()) {
            int planet = Integer.parseInt(combat.planet().substring(0, combat.planet().indexOf(' ')));
            int owner = owner(players, combat.owner());
            boolean conquered = combat.result().startsWith("Conquered by ");
            int newOwner = conquered ? owner(players, conquerer(combat.result())) : owner;
            String keeper = conquered ? "Attacks" : "Defends";
            int fighters = combat.participants().stream()
                    .filter(p -> p.stance().equals(keeper) && owner(players, p.empire()) == newOwner)
                    .mapToInt(p -> Math.max(0, p.fighters() - p.fightersLost())).sum();
            Seen old = planets.get(planet);
            planets.put(planet, new Seen(newOwner, conquered ? combat.pdu() / 2 : combat.pdu(), fighters,
                    conquered ? 50 : old.morale(), turn));
            boolean mine = owner == me || combat.participants().stream().anyMatch(p -> owner(players, p.empire()) == me);
            if (mine) {
                combat.participants().stream().filter(p -> p.stance().equals("Attacks"))
                        .map(p -> owner(players, p.empire())).filter(p -> p > 0 && p != me && owner == me)
                        .forEach(p -> attackedBy.put(p, turn));
                if (latest && owner == me) {
                    threatened.merge(planet, 1, Integer::sum);
                    if (conquered && newOwner != me) {
                        lostPlanets.add(planet);
                    }
                }
                if (latest && conquered && newOwner == me) {
                    wonPlanets.add(planet);
                }
            }
        }
        for (TurnReport.Planet own : report.planets()) {
            planets.put(own.number(), new Seen(me, own.pdu(), own.fighters(), own.morale(), turn));
        }
    }

    private static String conquerer(String result) {
        String rest = result.substring("Conquered by ".length());
        int renamed = rest.indexOf(" and renamed ");
        return stripDot(renamed >= 0 ? rest.substring(0, renamed) : rest);
    }

    private static String stripDot(String text) {
        String stripped = text.strip();
        return stripped.endsWith(".") ? stripped.substring(0, stripped.length() - 1) : stripped;
    }

    private static int owner(Map<String, Integer> players, String label) {
        return players.getOrDefault(label.toLowerCase(Locale.ROOT), -1);
    }

    Optional<Seen> planet(int number) {
        return Optional.ofNullable(planets.get(number));
    }

    Map<Integer, Seen> planets() {
        return planets;
    }

    /** Empires that attacked the bot's planets since {@code sinceTurn}. */
    boolean attackedSince(int player, int sinceTurn) {
        return attackedBy.getOrDefault(player, -1) >= sinceTurn;
    }

    /** The bot's planets attacked in the latest turn. */
    boolean threatened(int planet) {
        return threatened.containsKey(planet);
    }

    List<Integer> wonPlanets() {
        return wonPlanets;
    }

    List<Integer> lostPlanets() {
        return lostPlanets;
    }
}
