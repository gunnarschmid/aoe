package com.nassoman.aoe.waitinglist;

import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.Focusable;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dnd.DragSource;
import com.vaadin.flow.component.dnd.DropTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Preference picker for the eight home planets (UC-010 Main Flow step 4, AF-1, AF-4).
 * <p>
 * A checkbox marks a planet as wanted; wanted planets come first, in their rank order,
 * and can be reordered by dragging or with the up and down buttons (for touch and
 * keyboard). Dropping a planet onto a wanted one gives it that rank; dropping it onto an
 * unranked one removes it from the ranking.
 */
public class HomePlanetRanking extends Composite<Div> {

    /** Text key (UC-036). */
    static final String UNRANKED_HINT = "waitinglist.ranking.unrankedHint";

    private final List<HomePlanet> planets;
    private final List<Integer> ranked = new ArrayList<>();
    private final Map<Integer, Row> rowsByPlanet = new HashMap<>();
    private final Div rows = new Div();
    private final Paragraph hint = new Paragraph(Texts.t(UNRANKED_HINT));

    public HomePlanetRanking(List<HomePlanet> planets, List<Integer> ranking) {
        this.planets = List.copyOf(planets);
        ranked.addAll(ranking);
        rows.addClassName("planet-ranking-rows");
        hint.addClassName("planet-ranking-hint");
        getContent().addClassName("planet-ranking");
        getContent().add(rows, hint);
        render();
    }

    /** Planet numbers, most wanted first (BR-01). */
    public List<Integer> getRanking() {
        return List.copyOf(ranked);
    }

    private void render() {
        render(null);
    }

    /**
     * Puts the rows in ranking order and updates their state. The rows are the same
     * components every time, and {@code focus} gets the keyboard focus back after its row
     * has moved.
     */
    private void render(Focusable<?> focus) {
        rows.removeAll();
        planetsInOrder().forEach(planet -> {
            Row row = rowOf(planet);
            row.update();
            rows.add(row.element);
        });
        hint.setVisible(ranked.size() < planets.size()); // AF-1
        if (focus != null) {
            focus.focus();
        }
    }

    private List<HomePlanet> planetsInOrder() {
        List<HomePlanet> ordered = new ArrayList<>();
        ranked.forEach(number -> ordered.add(planet(number)));
        planets.stream().filter(planet -> !ranked.contains(planet.number())).forEach(ordered::add);
        return ordered;
    }

    private Row rowOf(HomePlanet planet) {
        return rowsByPlanet.computeIfAbsent(planet.number(), number -> new Row(planet));
    }

    /** One planet's row: rank, checkbox, up and down; draggable and a drop target. */
    private final class Row {

        final Div element = new Div();
        final Span rank = new Span();
        final Checkbox wanted;
        final Button up;
        final Button down;
        final Div arrows;
        final HomePlanet planet;

        Row(HomePlanet planet) {
            this.planet = planet;
            rank.addClassName("planet-ranking-rank");
            wanted = new Checkbox(planet.label());
            wanted.addValueChangeListener(e -> {
                if (!e.isFromClient()) {
                    return;
                }
                if (e.getValue()) {
                    ranked.add(planet.number());
                } else {
                    ranked.remove(Integer.valueOf(planet.number()));
                }
                render(wanted);
            });
            up = arrow(VaadinIcon.ARROW_UP, Texts.t("waitinglist.ranking.up", planet.name()));
            up.addClickListener(e -> move(planet.number(), -1, up));
            down = arrow(VaadinIcon.ARROW_DOWN, Texts.t("waitinglist.ranking.down", planet.name()));
            down.addClickListener(e -> move(planet.number(), +1, down));
            arrows = new Div(up, down);
            arrows.addClassName("planet-ranking-arrows");
            element.add(rank, wanted, arrows);
            element.addClassName("planet-ranking-row");

            DragSource<Div> source = DragSource.create(element);
            source.setDragData(planet.number());
            DropTarget<Div> target = DropTarget.create(element);
            target.addDropListener(e -> e.getDragData()
                    .filter(Integer.class::isInstance).map(Integer.class::cast)
                    .filter(dragged -> dragged != planet.number())
                    .ifPresent(dragged -> dropOn(dragged, planet.number())));
        }

        void update() {
            int position = ranked.indexOf(planet.number()) + 1; // 0 when unranked
            rank.setText(position > 0 ? position + "." : "");
            wanted.setValue(position > 0);
            up.setEnabled(position > 1);
            down.setEnabled(position > 0 && position < ranked.size());
            arrows.setVisible(position > 0);
            element.setClassName("ranked", position > 0);
            element.setClassName("unranked", position == 0);
        }
    }

    private static Button arrow(VaadinIcon icon, String label) {
        Button button = new Button(icon.create());
        button.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        button.setAriaLabel(label);
        button.setTooltipText(label);
        return button;
    }

    /** Moves a ranked planet one place up (-1) or down (+1). */
    private void move(int number, int step, Button pressed) {
        int index = ranked.indexOf(number);
        ranked.remove(index);
        ranked.add(index + step, number);
        // Keep the focus on the arrow, unless it cannot be used any more at the new place.
        Row row = rowsByPlanet.get(number);
        render(null);
        Button focus = pressed.isEnabled() ? pressed : (pressed == row.up ? row.down : row.up);
        focus.focus();
    }

    private void dropOn(int dragged, int target) {
        int targetIndex = ranked.indexOf(target);
        ranked.remove(Integer.valueOf(dragged));
        if (targetIndex >= 0) {
            ranked.add(Math.min(targetIndex, ranked.size()), dragged);
        }
        render();
    }

    private HomePlanet planet(int number) {
        return planets.stream().filter(p -> p.number() == number).findFirst().orElseThrow();
    }
}
