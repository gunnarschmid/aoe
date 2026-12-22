package com.nassoman.aoe.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Span;

/**
 * Frame of the standalone pages (start page, login, sign-up, settings): the application
 * name above one centered column of content. Styles in {@code styles.css}.
 */
public abstract class PublicPage extends Main {

    private final Div column = new Div();

    protected PublicPage() {
        addClassName("public-page");
        column.addClassName("public-page-column");
        Span brand = new Span("Ashes of Empire");
        brand.addClassName("public-page-brand");
        column.add(brand);
        add(column);
    }

    /** A wider column, for pages with a table (e.g. the admin's games list). */
    protected void useWideColumn() {
        column.addClassName("public-page-column-wide");
    }

    /** Adds components below the application name. */
    protected void addContent(Component... components) {
        column.add(components);
    }

    /** Removes everything below the application name. */
    protected void clearContent() {
        column.getChildren().skip(1).toList().forEach(column::remove);
    }
}
