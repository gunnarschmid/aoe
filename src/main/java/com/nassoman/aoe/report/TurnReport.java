package com.nassoman.aoe.report;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * One player's report of one evaluated turn (UC-012). Built only from data the player
 * may see (BR-01); it never changes once the turn is evaluated (BR-05).
 *
 * @param participating false for turns after the empire left the game (AF-1): then only
 *                      the Galactic Media is filled
 * @param nextDeadline  the deadline of the open turn, or null
 */
public record TurnReport(int gameNumber, String gameName, int turnNumber, List<Integer> turns, boolean participating,
                         int playerNumber, String rulerName, String empireName, Instant nextDeadline,
                         List<Relation> relations, List<Planet> planets, List<Gnp> gnp, List<FleetGroup> fleets,
                         List<Cargo> cargo, Status status, List<Combat> combats, List<Ally> allies,
                         List<Planet> spyReports, List<Message> messages, List<News> news, String neutralStrategy)
        implements Serializable {

    /** Main Flow step 3: effective PV to one player (1 to oneself). */
    public record Relation(int playerNumber, String rulerName, int pv) implements Serializable {
    }

    /** Main Flow step 4: one planet with its details; FI and TR are own ships in orbit. */
    public record Planet(int number, String name, String owner, int gip, int morale, int workforce,
                         BigDecimal productionRate, int homeDefense, int fuel, int ore, int rare, int pdu,
                         int fuelPlants, int orePlants, int rarePlants, int fighterYards, int transporterYards,
                         int fighters, int transporters) implements Serializable {
    }

    /** Main Flow step 5: the 12 category ranks and GNP of one empire (BR-02: ranks only). */
    public record Gnp(int position, int playerNumber, String rulerName, List<Integer> ranks, BigDecimal gnp)
            implements Serializable {
    }

    /** Main Flow step 6: ships heading for, or orbiting, one planet. */
    public record FleetGroup(String destination, List<Ships> ships) implements Serializable {
    }

    /** @param stage I (in orbit), D, D+1, D+2 or D+3 */
    public record Ships(String stage, int fighters, int transporters) implements Serializable {
    }

    /** Main Flow step 6: a cargo shipment in transit; cargo has no owner in flight. */
    public record Cargo(String type, String good, int ships, String origin, String destination, String stage)
            implements Serializable {
    }

    /** Main Flow step 7 */
    public record Status(int planets, int workforce, int stockPiles, int gip, int pdu, int fuelPlants, int orePlants,
                         int rarePlants, int fighterYards, int transporterYards, int fighters, int transporters,
                         int fighterMorale, int transporterMorale, int politicalPoints) implements Serializable {
    }

    /** Main Flow step 8 */
    public record Combat(String planet, String owner, int pdu, String result, List<Participant> participants)
            implements Serializable {
    }

    public record Participant(String empire, String stance, int fighters, int transporters, int fightersLost,
                              int transportersLost) implements Serializable {
    }

    /** Main Flow step 9, BR-03, BR-04 */
    public record Ally(int playerNumber, String rulerName, List<Relation> relations, List<FleetGroup> fleets)
            implements Serializable {
    }

    /** Main Flow step 10 */
    /** @param realSender who really sent it, for the game master only (UC-007 BR-04); else null */
    public record Message(String sender, String body, boolean express, String realSender) implements Serializable {

        public Message(String sender, String body, boolean express) {
            this(sender, body, express, null);
        }
    }

    /**
     * Main Flow step 11, BR-06: players never see the author of player press.
     *
     * @param author the authoring empire, for the game master only (UC-007 BR-04); else null
     */
    public record News(String source, String body, String author) implements Serializable {

        /** For players: without the author. */
        public News(String source, String body) {
            this(source, body, null);
        }
    }

    public boolean hasCombat() {
        return !combats.isEmpty();
    }

    public boolean hasIntelligence() {
        return !allies.isEmpty() || !spyReports.isEmpty() || !messages.isEmpty();
    }
}
