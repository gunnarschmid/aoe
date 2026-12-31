package com.nassoman.aoe.i18n;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.VaadinSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.text.NumberFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Arrays;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/**
 * The application's texts in every offered language (UC-036).
 * <p>
 * Texts live in {@code src/main/resources/i18n/<area>.properties} (English, the base) and
 * {@code <area>_de.properties} (German), UTF-8. A key missing in German falls back to English
 * (BR-12); the server's own default locale never plays a part. Texts with parameters are
 * {@link MessageFormat} patterns, so their apostrophes are doubled ({@code ''}); texts without
 * parameters are used as written. A number in a plain {@code {0}} is inserted without thousands
 * separators, decimals in the language's way of writing them (BR-06); {@code {0,choice,…}} works
 * for plurals.
 * <p>
 * Components use {@code getTranslation(key, args)}; other code uses {@link #t(String, Object...)}
 * for the language in effect, or {@link #t(Locale, String, Object...)} for a given one (mails).
 */
public final class Texts {

    private static final Logger log = LoggerFactory.getLogger(Texts.class);

    /** Language tag ("en", "de") to key to text. */
    private static final Map<String, Map<String, String>> TEXTS = load();

    private static final Pattern PLAIN = Pattern.compile("\\{(\\d+)}");

    private Texts() {
    }

    /** The language in effect for the current UI or session; English outside of one. */
    public static Locale locale() {
        UI ui = UI.getCurrent();
        if (ui != null && ui.getLocale() != null) {
            return Languages.supported(ui.getLocale());
        }
        VaadinSession session = VaadinSession.getCurrent();
        if (session != null && session.getLocale() != null) {
            return Languages.supported(session.getLocale());
        }
        return Languages.ENGLISH;
    }

    /** The text in the language in effect. */
    public static String t(String key, Object... args) {
        return t(locale(), key, args);
    }

    /** The text in a given language, e.g. for an email to another user. */
    public static String t(Locale locale, String key, Object... args) {
        Locale language = Languages.supported(locale);
        String pattern = TEXTS.getOrDefault(language.getLanguage(), Map.of()).get(key);
        if (pattern == null) {
            pattern = TEXTS.get(Languages.ENGLISH.getLanguage()).get(key);
        }
        if (pattern == null) {
            log.warn("No text for key {}", key);
            return key;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        return new MessageFormat(plainNumbers(pattern, args.length), language).format(withPlainNumbers(args, language));
    }

    /**
     * A plain {@code {n}} becomes {@code {count+n}}: an extra argument with the number already
     * written out, so that {@code {n,choice,…}} in the same text still gets the number itself.
     * Quoted parts of the pattern are left alone.
     */
    private static String plainNumbers(String pattern, int count) {
        StringBuilder result = new StringBuilder(pattern.length() + 8);
        boolean quoted = false;
        int depth = 0;
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '\'' ) {
                quoted = !quoted;
            } else if (!quoted && c == '{') {
                Matcher plain = PLAIN.matcher(pattern).region(i, pattern.length());
                if (depth == 0 && plain.lookingAt()) {
                    result.append('{').append(count + Integer.parseInt(plain.group(1))).append('}');
                    i = plain.end() - 1;
                    continue;
                }
                depth++;
            } else if (!quoted && c == '}') {
                depth--;
            }
            result.append(c);
        }
        return result.toString();
    }

    private static Object[] withPlainNumbers(Object[] args, Locale language) {
        Object[] all = Arrays.copyOf(args, args.length * 2);
        for (int i = 0; i < args.length; i++) {
            all[args.length + i] = args[i] instanceof Number number ? plain(number, language).format(number) : args[i];
        }
        return all;
    }

    /** Whether the key has a text (in English, which every key has). */
    public static boolean has(String key) {
        return TEXTS.get(Languages.ENGLISH.getLanguage()).containsKey(key);
    }

    /** The keys of one language, for the completeness test (BR-12). */
    static Set<String> keys(Locale language) {
        return TEXTS.getOrDefault(language.getLanguage(), Map.of()).keySet();
    }

    /** The raw pattern of a key in one language, or null. */
    static String pattern(Locale language, String key) {
        return TEXTS.getOrDefault(language.getLanguage(), Map.of()).get(key);
    }

    /** Whole numbers as plain digits, decimals with their own scale, in the language's way (BR-06). */
    private static NumberFormat plain(Number number, Locale language) {
        NumberFormat format = NumberFormat.getNumberInstance(language);
        format.setGroupingUsed(false);
        int scale = number instanceof BigDecimal decimal ? Math.max(0, decimal.scale()) : 0;
        if (number instanceof Double || number instanceof Float) {
            scale = 2;
        }
        format.setMinimumFractionDigits(scale);
        format.setMaximumFractionDigits(scale);
        return format;
    }

    private static Map<String, Map<String, String>> load() {
        Map<String, Map<String, String>> texts = new HashMap<>();
        Languages.OFFERED.forEach(l -> texts.put(l.getLanguage(), new HashMap<>()));
        try {
            for (Resource resource : new PathMatchingResourcePatternResolver(Texts.class.getClassLoader())
                    .getResources("classpath*:i18n/*.properties")) {
                String file = resource.getFilename();
                String base = file.substring(0, file.length() - ".properties".length());
                int underscore = base.lastIndexOf('_');
                String language = underscore < 0 ? Languages.ENGLISH.getLanguage() : base.substring(underscore + 1);
                Map<String, String> target = texts.get(language);
                if (target == null) {
                    continue; // a language that is not offered
                }
                Properties properties = new Properties();
                try (Reader reader = new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8)) {
                    properties.load(reader);
                }
                properties.forEach((k, v) -> {
                    String previous = target.put((String) k, (String) v);
                    if (previous != null) {
                        log.warn("Text {} is defined twice for {}", k, language);
                    }
                });
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return texts;
    }
}
