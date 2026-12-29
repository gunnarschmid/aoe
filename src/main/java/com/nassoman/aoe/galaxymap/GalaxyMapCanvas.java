package com.nassoman.aoe.galaxymap;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.Svg;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.function.SerializableConsumer;
import tools.jackson.databind.JsonNode;

/**
 * The drawn map (UC-035 Main Flow steps 2–6): the SVG of {@link GalaxyMapSvg} inside an element
 * that zooms and pans it in the browser ({@code galaxy-map.js}). Clicking a planet reports its
 * number; the click that ends a drag does not.
 */
@Tag("aoe-galaxy-map")
@JsModule("./galaxy-map.js")
public class GalaxyMapCanvas extends Component implements HasStyle, HasSize {

    /** The planet clicked, or null when the click was not on a planet or ended a drag. */
    static final String CLICKED_PLANET =
            "event.currentTarget.closest('aoe-galaxy-map')?._dragged ? null"
                    + " : (event.target.closest('[data-planet]')?.getAttribute('data-planet') ?? '')";

    private final Svg svg = new Svg();
    private String drawing = "";

    public GalaxyMapCanvas() {
        addClassName("galaxy-map-canvas");
        svg.addClassName("galaxy-map-drawing");
        getElement().appendChild(svg.getElement());
    }

    public void setMap(GalaxyMap map) {
        drawing = GalaxyMapSvg.render(map);
        svg.setSvg(drawing);
    }

    /** Main Flow step 9: the planet clicked, or {@code null} for a click on empty space; a drag is no click. */
    public void addPlanetClickListener(SerializableConsumer<Integer> listener) {
        svg.getElement().addEventListener("click", e -> {
            JsonNode value = e.getEventData().get(CLICKED_PLANET);
            if (value != null && !value.isNull()) { // null: the click ended a drag
                listener.accept(value.asString().isBlank() ? null : Integer.parseInt(value.asString()));
            }
        }).addEventData(CLICKED_PLANET);
    }

    /** Layer and highlight switches: class names on the drawing, styled in {@code styles.css}. */
    public void setDrawingClass(String className, boolean set) {
        svg.setClassName(className, set);
    }

    public boolean hasDrawingClass(String className) {
        return svg.hasClassName(className);
    }

    public void zoomIn() {
        getElement().callJsFunction("zoomIn");
    }

    public void zoomOut() {
        getElement().callJsFunction("zoomOut");
    }

    /** Rings the planet whose details are shown; {@code null} removes the ring. */
    public void markSelected(Integer planet) {
        getElement().callJsFunction("markSelected", planet);
    }

    public void fit() {
        getElement().callJsFunction("fit");
    }

    /** For tests: the SVG as drawn. */
    public String drawing() {
        return drawing;
    }
}
