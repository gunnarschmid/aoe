package com.nassoman.aoe.bots;

import java.util.List;
import java.util.random.RandomGenerator;

/**
 * What bots write: names, press and replies in a ruler's voice (UC-034 BR-09). Nothing here
 * says, or hints, that a bot wrote it, and nothing names another ruler (UC-018 BR-02).
 */
final class BotWriting {

    /** At most 15 characters each (UC-017 BR-03). */
    static final List<String> RULERS = List.of("Aurelian", "Kestrel", "Valdris", "Oriana", "Thorne", "Casimir", "Selene",
            "Draxus", "Ilyra", "Marek", "Zenobia", "Corvin", "Halvar", "Isolde", "Taren", "Vesna", "Octavia", "Ravel");
    static final List<String> EMPIRES = List.of("Ashen Throne", "Iron Concord", "Star Dominion", "Veil Republic",
            "Ember League", "Void Compact", "Silver Reach", "Crimson Hold", "Azure Accord", "Obsidian Rule", "Solar Union",
            "Night Covenant", "Amber Realm", "Frost Sovereign");

    private BotWriting() {
    }

    static String greeting(String empire, RandomGenerator random) {
        return one(random, List.of(
                "The " + empire + " greets the rulers of the galaxy.\nWe seek trade and peace, but we will defend what is ours.",
                "From this day the " + empire + " takes its place among the stars.\nFriends will find us generous; enemies will find us ready.",
                "The " + empire + " has risen.\nLet those who want peace say so. Let the others prepare."));
    }

    static String victory(String empire, RandomGenerator random) {
        return one(random, List.of(
                "Another world has joined the " + empire + ".\nIts people may look forward to order and prosperity.",
                "The banners of the " + empire + " fly over a new world tonight.",
                "The " + empire + " grows. Those who stand in our way are warned."));
    }

    static String warCry(String empire, RandomGenerator random) {
        return one(random, List.of(
                "The fleets of the " + empire + " do not forget an injury.",
                "We did not choose this war, but the " + empire + " will finish it.",
                "Let it be known: the " + empire + " answers every attack in kind."));
    }

    static String offerFriendship(String empire, RandomGenerator random) {
        return one(random, List.of(
                "Greetings from the " + empire + ". Our worlds are far apart and have no quarrel. "
                        + "We raise our relations with you and hope you will do the same, for an alliance that serves us both.",
                "The " + empire + " proposes friendship. We have raised our relations with you; "
                        + "an alliance would let us both look to other horizons."));
    }

    static String acceptFriendship(String empire, RandomGenerator random) {
        return one(random, List.of(
                "Your words are welcome. The " + empire + " raises its relations with you. May our fleets never meet in anger.",
                "The " + empire + " accepts your hand. We raise our relations with you and expect you to do the same."));
    }

    static String answerThreat(String empire, RandomGenerator random) {
        return one(random, List.of(
                "Threats do not frighten the " + empire + ". Our fleets are ready.",
                "The " + empire + " has heard you. Come, if you dare; our worlds are well defended."));
    }

    private static String one(RandomGenerator random, List<String> texts) {
        return texts.get(random.nextInt(texts.size()));
    }
}
