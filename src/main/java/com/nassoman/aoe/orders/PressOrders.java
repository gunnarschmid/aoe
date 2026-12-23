package com.nassoman.aoe.orders;

import java.io.Serializable;
import java.util.List;

/**
 * The Press & messages section of an empire in a turn (UC-018).
 *
 * @param body             the press text of this turn, empty if none is written
 * @param signature        the signature of the press, or the default one
 * @param recipients       the other empires still in the game (AF-3)
 * @param sent             messages written this turn, queued or (express) delivered
 * @param received         express messages delivered to this empire this turn (AF-2)
 */
public record PressOrders(String body, String signature, List<Recipient> recipients, List<MessageItem> sent,
                          List<MessageItem> received) implements Serializable {

    public static final int MAX_LINES = 8;
    /** A line holds up to this many characters; a longer one counts as several. */
    public static final int LINE_WIDTH = 80;
    public static final int MAX_SIGNATURE = 50;
    public static final int MAX_MESSAGE = 2000;

    public static final PressOrders NONE = new PressOrders("", "", List.of(), List.of(), List.of());

    /** An empire a message can go to. */
    public record Recipient(int playerNumber, String ruler) implements Serializable {
        public String label() {
            return playerNumber + " " + ruler;
        }
    }

    /**
     * A secret message, seen by its sender or (when delivered) its recipient.
     *
     * @param other the recipient for a sent message, the sender (or "Unknown sender") for a received one
     */
    public record MessageItem(long id, String other, String body, boolean express, boolean showSender,
                              boolean delivered) implements Serializable {
    }

    public boolean hasPress() {
        return !body.isBlank();
    }

    /** BR-01: the lines a text takes, with trailing empty lines left out. */
    public static int lines(String text) {
        String trimmed = text == null ? "" : text.stripTrailing();
        if (trimmed.isEmpty()) {
            return 0;
        }
        int lines = 0;
        for (String line : trimmed.split("\\R", -1)) {
            lines += Math.max(1, (line.stripTrailing().length() + LINE_WIDTH - 1) / LINE_WIDTH);
        }
        return lines;
    }
}
