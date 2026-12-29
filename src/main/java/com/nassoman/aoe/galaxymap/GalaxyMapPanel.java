package com.nassoman.aoe.galaxymap;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.radiobutton.RadioGroupVariant;
import com.vaadin.flow.function.SerializableConsumer;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * UC-035: the galaxy map with its controls (Main Flow steps 2–10): zoom, layers, a legend that
 * highlights one empire, and the details of the planet clicked.
 */
public class GalaxyMapPanel extends Composite<Div> {

    static final String NO_PLANET = "Select a planet to see what is known about it.";
    static final String PALE_NOTE = "Pale: owner not seen in this turn.";
    static final String SHIPS_NOTE = "Ships: FI/TR. In transit: the stage D … D+3.";
    static final String TRAVEL_NOTE = "Badges: travel time in turns from the selected planet.";

    /** Layer switches (Main Flow step 5): label and the class that hides the layer. */
    static final Map<String, String> LAYERS = layers();

    private static Map<String, String> layers() {
        Map<String, String> layers = new LinkedHashMap<>();
        layers.put("Fleets in transit", "hide-transit");
        layers.put("Fleets in orbit", "hide-orbit");
        layers.put("Cargo", "hide-cargo");
        layers.put("Planet names", "hide-names");
        return Collections.unmodifiableMap(layers);
    }

    private final GalaxyMap map;
    private final SerializableConsumer<Integer> openOwnPlanet;
    private final GalaxyMapCanvas canvas = new GalaxyMapCanvas();
    private final Div details = new Div();
    private final Div legend = new Div();
    private final RadioButtonGroup<Integer> reach = new RadioButtonGroup<>("Reach");
    private Integer highlighted;
    private Integer selected;

    /**
     * @param controls      shown before the zoom buttons, e.g. the AF-3 switch; may be null
     * @param openOwnPlanet opens an own planet in the Planets tab (Main Flow step 10); may be null
     */
    public GalaxyMapPanel(GalaxyMap map, Component controls, SerializableConsumer<Integer> openOwnPlanet) {
        this.map = map;
        this.openOwnPlanet = openOwnPlanet;
        Div root = getContent();
        root.addClassName("galaxy-map");

        Div toolbar = new Div();
        toolbar.addClassName("galaxy-map-toolbar");
        if (controls != null) {
            toolbar.add(controls);
        }
        Button zoomIn = iconButton(VaadinIcon.PLUS, "Zoom in", canvas::zoomIn);
        Button zoomOut = iconButton(VaadinIcon.MINUS, "Zoom out", canvas::zoomOut);
        Button fit = iconButton(VaadinIcon.EXPAND_SQUARE, "Fit to width", canvas::fit);
        Div zoom = new Div(zoomIn, zoomOut, fit);
        zoom.addClassName("galaxy-map-zoom");
        Div layers = new Div();
        layers.addClassName("galaxy-map-layers");
        LAYERS.forEach((label, hidden) -> {
            Checkbox box = new Checkbox(label, true);
            box.addValueChangeListener(e -> canvas.setDrawingClass(hidden, !e.getValue()));
            layers.add(box);
        });
        reach.setItems(0, 1, 2, 3);
        reach.setItemLabelGenerator(GalaxyMapPanel::reachLabel);
        reach.setValue(0);
        reach.addThemeVariants(RadioGroupVariant.AURA_HORIZONTAL);
        reach.addClassName("galaxy-map-reach");
        reach.setTooltipText("Select a planet to see what is within reach of it.");
        reach.addValueChangeListener(e -> {
            for (int r = 1; r <= 3; r++) {
                canvas.setDrawingClass("reach-" + r, e.getValue() != null && e.getValue() == r);
            }
        });
        toolbar.add(zoom, layers, reach);

        canvas.setMap(map);
        canvas.addPlanetClickListener(this::select);

        legend.addClassName("galaxy-map-legend");
        showLegend();
        details.addClassName("galaxy-map-details");
        showDetails();

        Div side = new Div(legend, details);
        side.addClassName("galaxy-map-side");
        Div body = new Div(canvas, side);
        body.addClassName("galaxy-map-body");
        root.add(toolbar, body);
    }

    public GalaxyMapCanvas canvas() {
        return canvas;
    }

    // --- Legend and highlight (Main Flow steps 7–8, BR-04) ---------------------------------

    private void showLegend() {
        legend.removeAll();
        legend.add(new H3("Empires"));
        Div entries = new Div();
        entries.addClassName("galaxy-map-legend-entries");
        for (GalaxyMap.Empire empire : map.empires()) {
            entries.add(legendEntry(empire.playerNumber(), empire.playerNumber() + " " + empire.rulerName(),
                    empire.empireName() + (empire.own() ? " · you" : "")));
        }
        entries.add(legendEntry(0, "Neutral", null));
        Paragraph pale = new Paragraph((map.trueState() ? "" : PALE_NOTE + " ") + SHIPS_NOTE + " " + TRAVEL_NOTE);
        pale.addClassName("galaxy-map-key");
        legend.add(entries, pale);
    }

    private NativeButton legendEntry(int player, String name, String empire) {
        Span swatch = new Span();
        swatch.addClassNames("galaxy-map-swatch", "owner-" + player);
        Span label = new Span(name);
        label.addClassName("galaxy-map-legend-name");
        Div text = new Div(label);
        if (empire != null) {
            Span sub = new Span(empire);
            sub.addClassName("galaxy-map-legend-empire");
            text.add(sub);
        }
        NativeButton entry = new NativeButton();
        entry.add(swatch, text);
        entry.addClassName("galaxy-map-legend-entry");
        entry.getElement().setAttribute("aria-pressed", "false");
        entry.getElement().setAttribute("data-player", String.valueOf(player));
        entry.addClickListener(e -> highlight(player));
        return entry;
    }

    /** Main Flow step 8: a second click on the same empire undoes the highlight. */
    public void highlight(int player) {
        if (highlighted != null) {
            canvas.setDrawingClass("highlight-" + highlighted, false);
        }
        highlighted = highlighted != null && highlighted == player ? null : player;
        canvas.setDrawingClass("highlight", highlighted != null);
        if (highlighted != null) {
            canvas.setDrawingClass("highlight-" + highlighted, true);
        }
        legend.getChildren().flatMap(Component::getChildren)
                .filter(c -> c.getElement().hasAttribute("data-player"))
                .forEach(c -> c.getElement().setAttribute("aria-pressed",
                        String.valueOf(highlighted != null && c.getElement().getAttribute("data-player").equals(String.valueOf(highlighted)))));
    }

    public Integer highlighted() {
        return highlighted;
    }

    // --- Planet details (Main Flow steps 9–10) -----------------------------------------------

    /** Shows the planet's details; {@code null}, a click on empty space, closes them. */
    public void select(Integer planet) {
        selected = planet;
        showDetails();
    }

    public Integer selected() {
        return selected;
    }

    /** Step 12, BR-12: 0 for "All", else the most turns a planet within reach may take. */
    public RadioButtonGroup<Integer> reach() {
        return reach;
    }

    static String reachLabel(int turns) {
        return switch (turns) {
            case 0 -> "All";
            case 1 -> "1 turn";
            default -> "up to " + turns + " turns";
        };
    }

    static String turns(int turns) {
        return turns == 1 ? "1 turn" : turns + " turns";
    }

    /** Step 16: the other planets by travel time from the selected one, 1 to 4 turns, in planet order. */
    public Map<Integer, List<GalaxyMap.Planet>> travelTimes() {
        Map<Integer, List<GalaxyMap.Planet>> groups = new TreeMap<>();
        if (selected != null) {
            map.planets().stream().filter(p -> p.number() != selected)
                    .forEach(p -> groups.computeIfAbsent(map.travelTurns(selected, p.number()), t -> new ArrayList<>()).add(p));
        }
        return groups;
    }

    /** Steps 11, 13, 15: badges, reach and the dashed line's labels for the selected planet (BR-13). */
    private void showTravel() {
        reach.setEnabled(selected != null);
        if (selected == null) {
            canvas.showTravel(null, Map.of(), Map.of());
            return;
        }
        Map<Integer, Integer> turns = new TreeMap<>();
        Map<Integer, String> labels = new TreeMap<>();
        for (GalaxyMap.Planet p : map.planets()) {
            if (p.number() != selected) {
                int t = map.travelTurns(selected, p.number());
                Integer arrival = map.arrival(selected, p.number());
                turns.put(p.number(), t);
                labels.put(p.number(), turns(t) + (arrival == null ? "" : " · arrives with turn " + arrival));
            }
        }
        canvas.showTravel(selected, turns, labels);
    }

    private void showDetails() {
        details.removeAll();
        canvas.markSelected(selected);
        showTravel();
        if (selected == null) {
            Paragraph hint = new Paragraph(NO_PLANET);
            hint.addClassName("galaxy-map-hint");
            details.add(hint);
            return;
        }
        GalaxyMap.Planet p = map.planet(selected);
        Button close = iconButton(VaadinIcon.CLOSE_SMALL, "Close", () -> {
            selected = null;
            showDetails();
        });
        close.addClassName("galaxy-map-details-close");
        H3 title = new H3(p.number() + " " + p.name());
        Div head = new Div(title, close);
        head.addClassName("galaxy-map-details-head");
        details.add(head);

        Span swatch = new Span();
        swatch.addClassNames("galaxy-map-swatch", "owner-" + p.owner());
        Div owner = new Div(swatch, new Span(ownerLabel(p.owner())));
        owner.addClassName("galaxy-map-details-owner");
        Paragraph seen = new Paragraph(map.trueState() ? "As it is in turn " + map.turnNumber() + "."
                : p.current() ? "Seen in this turn." : "Last seen in turn " + p.lastSeen() + ".");
        seen.addClassName("galaxy-map-details-seen");
        details.add(owner, seen);

        if (p.details() != null) {
            GalaxyMap.Details d = p.details();
            Paragraph source = new Paragraph(d.source() + ", turn " + d.turn() + ":");
            source.addClassName("galaxy-map-details-source");
            DescriptionList values = new DescriptionList();
            values.addClassName("galaxy-map-values");
            value(values, "GIP", d.gip());
            value(values, "PM%", d.morale());
            value(values, "A", d.workforce());
            if (d.productionRate() != null) {
                value(values, "PR", d.productionRate().setScale(3, RoundingMode.HALF_UP).toPlainString());
            }
            value(values, "HD", d.homeDefense());
            value(values, "PDU", d.pdu());
            value(values, "FI", d.fighters());
            value(values, "TR", d.transporters());
            details.add(source, values);
        }

        List<String> ships = map.fleets().stream().filter(f -> f.destination() == p.number())
                .map(f -> ownerLabel(f.owner()) + ": " + GalaxyMapSvg.ships(f) + ", "
                        + (f.inOrbit() ? "in orbit" : GalaxyMapSvg.stage(f.turnsRemaining(), false) + " from " + f.origin())
                        + GalaxyMapSvg.sourceNote(f.source()))
                .collect(Collectors.toList());
        map.cargo().stream().filter(c -> c.destination() == p.number())
                .forEach(c -> ships.add(c.ships() + " cargo ships " + c.type() + " (" + c.good() + "), "
                        + GalaxyMapSvg.stage(c.turnsRemaining(), true) + " from " + c.origin()));
        ships.addAll(p.notes());
        if (!ships.isEmpty()) {
            Div list = new Div();
            list.addClassName("galaxy-map-details-ships");
            list.add(new Span("Ships known here:"));
            ships.forEach(s -> list.add(new Paragraph(s)));
            details.add(list);
        }

        if (openOwnPlanet != null && map.viewer() != 0 && p.owner() == map.viewer() && !map.trueState()) {
            Button open = new Button("Show in Planets tab", e -> openOwnPlanet.accept(p.number()));
            open.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
            open.addClassName("galaxy-map-details-open");
            details.add(open);
        }

        Div travel = new Div();
        travel.addClassName("galaxy-map-details-travel");
        travel.add(new Span("Travel times:"));
        travelTimes().forEach((t, planets) -> {
            Span group = new Span(turns(t) + ": ");
            group.addClassName("galaxy-map-travel-turns");
            Paragraph line = new Paragraph(group, new Span(planets.stream().map(q -> q.number() + " " + q.name())
                    .collect(Collectors.joining(", "))));
            travel.add(line);
        });
        details.add(travel);
    }

    private String ownerLabel(int player) {
        if (player == 0) {
            return "Neutral";
        }
        return map.empires().stream().filter(e -> e.playerNumber() == player).findFirst()
                .map(e -> e.rulerName() + " (player " + player + (e.own() ? ", you" : "") + ")")
                .orElse("Player " + player);
    }

    private static void value(DescriptionList list, String term, Object value) {
        if (value != null) {
            list.add(new DescriptionList.Term(term), new DescriptionList.Description(String.valueOf(value)));
        }
    }

    private static Button iconButton(VaadinIcon icon, String label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.TERTIARY);
        button.setAriaLabel(label);
        button.setTooltipText(label);
        return button;
    }
}
