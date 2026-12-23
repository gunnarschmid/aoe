package com.nassoman.aoe.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.page.ExtendedClientDetails;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/**
 * Deadlines are stored as instants and shown in the browser's time zone.
 */
public final class BrowserTime {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm", Locale.ENGLISH);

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
        return instant == null ? "–" : FORMAT.format(instant.atZone(zone));
    }
}
