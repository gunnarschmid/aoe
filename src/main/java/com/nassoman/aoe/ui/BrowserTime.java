package com.nassoman.aoe.ui;

import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.page.ExtendedClientDetails;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * Deadlines are stored as instants and shown in the browser's time zone and the user's language.
 */
public final class BrowserTime {

    private BrowserTime() {
    }

    /** The browser's zone, or UTC when the browser has not reported one. */
    public static ZoneId zone() {
        return Optional.ofNullable(UI.getCurrent())
                .map(ui -> ui.getPage().getExtendedClientDetails())
                .map(ExtendedClientDetails::getZoneId)
                .orElse(ZoneOffset.UTC);
    }

    public static String format(Instant instant) {
        return format(instant, zone());
    }

    /** In a given time zone, e.g. for text that other users read later. */
    public static String format(Instant instant, ZoneId zone) {
        return format(instant, zone, Texts.locale());
    }

    /** UC-036 BR-06: in a given time zone and language, e.g. for an email. */
    public static String format(Instant instant, ZoneId zone, Locale language) {
        return instant == null ? "–"
                : DateTimeFormatter.ofPattern(Texts.t(language, "format.dateTime"), language).format(instant.atZone(zone));
    }
}
