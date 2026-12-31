package com.nassoman.aoe.i18n;

import java.util.List;
import java.util.Locale;

/**
 * The languages the application offers (UC-036 BR-01): English first, as default and fallback.
 */
public final class Languages {

    public static final Locale ENGLISH = Locale.ENGLISH;
    public static final Locale GERMAN = Locale.GERMAN;

    /** In the order of the language select; the first one is the fallback. */
    public static final List<Locale> OFFERED = List.of(ENGLISH, GERMAN);

    private Languages() {
    }

    /** The offered language of a tag such as "de" or "de-AT", or null if none is offered. */
    public static Locale of(String tag) {
        if (tag == null || tag.isBlank()) {
            return null;
        }
        String language = Locale.forLanguageTag(tag.strip()).getLanguage();
        return OFFERED.stream().filter(l -> l.getLanguage().equals(language)).findFirst().orElse(null);
    }

    /** An offered language for any locale, English if it is not offered. */
    public static Locale supported(Locale locale) {
        Locale offered = locale == null ? null : of(locale.toLanguageTag());
        return offered == null ? ENGLISH : offered;
    }

    /**
     * BR-03: the first of the browser's preferred languages that is offered, in the browser's
     * order; English if none is, or if the browser sends none.
     */
    public static Locale fromAcceptLanguage(String header) {
        if (header != null && !header.isBlank()) {
            try {
                for (Locale.LanguageRange range : Locale.LanguageRange.parse(header)) {
                    Locale offered = of(range.getRange());
                    if (offered != null) {
                        return offered;
                    }
                }
            } catch (IllegalArgumentException ignored) {
                // a malformed header counts as none
            }
        }
        return ENGLISH;
    }

    /** BR-10: the language's own name, e.g. "English", "Deutsch". */
    public static String nameOf(Locale language) {
        String name = language.getDisplayLanguage(language);
        return name.isEmpty() ? language.toLanguageTag() : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
