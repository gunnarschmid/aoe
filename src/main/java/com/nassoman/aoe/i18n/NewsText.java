package com.nassoman.aoe.i18n;

import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.ui.BrowserTime;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * System items of the Galactic Media in every language (UC-036 BR-07, BR-08).
 * <p>
 * A system item stores its English text as the body, which the bots and the evaluation read,
 * and in addition its message key and parameters, from which each reader gets it in their own
 * language. Parameters are names as written (planets, rulers, empires), numbers, other texts
 * given as {@link #text(String, Object...)}, which are translated too (e.g. "the neutrals"), and
 * times given as {@link #time(Instant)}, shown in the reader's time zone and language.
 */
public final class NewsText {

    /** Marks a parameter that is itself a message: a JSON array of its key and parameters. */
    private static final String KEY_PREFIX = "i18n:";

    /** Marks a parameter that is a time, as epoch seconds. */
    private static final String TIME_PREFIX = "time:";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private NewsText() {
    }

    /** A parameter that is a message of its own, translated as well. */
    public static String text(String key, Object... args) {
        List<String> message = new ArrayList<>();
        message.add(key);
        message.addAll(strings(args));
        return KEY_PREFIX + JSON.writeValueAsString(message);
    }

    /** A parameter that is a time (e.g. a deadline), shown in the reader's time zone and language. */
    public static String time(Instant instant) {
        return TIME_PREFIX + instant.getEpochSecond();
    }

    /** Fills a system item: the English body and the translatable message. */
    public static void apply(NewsItem item, String key, Object... args) {
        List<String> values = strings(args);
        item.setBody(format(Languages.ENGLISH, key, values));
        item.setMessage(key, JSON.writeValueAsString(values));
    }

    /** The English text of a message, e.g. for a log or a test. */
    public static String english(String key, Object... args) {
        return format(Languages.ENGLISH, key, strings(args));
    }

    /** The item in a reader's language: as stored if it has no message (older or written items). */
    public static String render(NewsItem item, Locale reader) {
        return render(item.getMessageKey(), item.getMessageArgs(), item.getBody(), reader);
    }

    /** The same, from the stored values. */
    public static String render(String key, String args, String body, Locale reader) {
        if (key == null || !Texts.has(key)) {
            return body;
        }
        List<String> values = args == null ? List.of() : JSON.readValue(args, new TypeReference<List<String>>() { });
        return format(reader, key, values);
    }

    private static String format(Locale language, String key, List<String> values) {
        Object[] filled = values.stream().map(v -> value(language, v)).toArray();
        return Texts.t(language, key, filled);
    }

    private static Object value(Locale language, String value) {
        if (value.matches("-?\\d{1,18}")) {
            return Long.parseLong(value); // a number, so that plurals work
        }
        if (value.startsWith(KEY_PREFIX)) {
            List<String> message = JSON.readValue(value.substring(KEY_PREFIX.length()), new TypeReference<List<String>>() { });
            return format(language, message.getFirst(), message.subList(1, message.size()));
        }
        if (value.startsWith(TIME_PREFIX)) {
            Instant instant = Instant.ofEpochSecond(Long.parseLong(value.substring(TIME_PREFIX.length())));
            return BrowserTime.format(instant, BrowserTime.zone(), language);
        }
        return value;
    }

    private static List<String> strings(Object[] args) {
        return Arrays.stream(args).map(String::valueOf).toList();
    }
}
