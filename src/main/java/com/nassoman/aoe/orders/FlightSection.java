package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.function.SerializableConsumer;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * The Flights section of the order sheet (UC-014): the orbits with ships and what is left
 * of them, a form for a new flight, and the flight orders so far. Every change is saved at
 * once through the callbacks.
 */
class FlightSection extends Div {

    static final String ARRIVAL_HINT = "orders.flights.arrivalHint";
    static final String NO_SHIPS = "orders.flights.noShips";
    static final String NO_FLIGHTS = "orders.flights.noFlights";

    /** A new flight as entered in the form. */
    record NewFlight(int origin, int destination, int fighters, int transporters) implements Serializable {
    }

    private final int turnNumber;
    private final boolean editable;
    private final SerializableConsumer<NewFlight> add;
    private final SerializableConsumer<Long> remove;

    private final Div orbits = new Div();
    private final Div orders = new Div();
    private final ComboBox<FlightOrbit> origin = new ComboBox<>(Texts.t("orders.from"));
    private final IntegerField fighters = new IntegerField("FI");
    private final IntegerField transporters = new IntegerField("TR");
    private final ComboBox<FlightDestination> destination = new ComboBox<>(Texts.t("orders.to"));
    private final Span travel = new Span();
    private final Div form = new Div();

    FlightSection(Flights flights, int turnNumber, boolean editable, SerializableConsumer<NewFlight> add,
                  SerializableConsumer<Long> remove) {
        this.turnNumber = turnNumber;
        this.editable = editable;
        this.add = add;
        this.remove = remove;
        addClassName("turn-report-section");
        addClassName("flight-section");
        if (editable) {
            add(muted(Texts.t(OrderSheetView.AUTOSAVE) + " " + Texts.t(ARRIVAL_HINT)));
        }
        orbits.addClassName("flight-orbits");
        orders.addClassName("flight-orders");
        buildForm();
        add(heading(Texts.t("orders.flights.shipsInOrbit")), orbits);
        if (editable) {
            add(form);
        }
        add(heading(Texts.t("orders.flights.flightOrders")), orders);
        update(flights);
    }

    private void buildForm() {
        form.addClassName("flight-form");
        origin.setItemLabelGenerator(FlightOrbit::label);
        origin.setPlaceholder(Texts.t("orders.flights.orbit"));
        destination.setItemLabelGenerator(d -> d.label() + " · " + d.stage());
        destination.setPlaceholder(Texts.t("orders.planet"));
        for (IntegerField field : new IntegerField[] {fighters, transporters}) {
            field.setMin(0);
            field.setPlaceholder("0");
            field.setManualValidation(true); // AF-1 caps the value itself
            field.addValueChangeListener(e -> cap(field));
        }
        origin.addValueChangeListener(e -> {
            FlightDestination previous = destination.getValue();
            destination.setItems(e.getValue() == null ? List.of() : e.getValue().destinations());
            if (previous != null && e.getValue() != null) {
                e.getValue().destinations().stream().filter(d -> d.planet() == previous.planet()).findFirst()
                        .ifPresent(destination::setValue); // keep the target when switching orbits
            }
            cap(fighters);
            cap(transporters);
            showTravel();
        });
        destination.addValueChangeListener(e -> showTravel());
        travel.addClassName("flight-travel");
        Button submit = new Button(Texts.t("orders.flights.add"), e -> submit());
        submit.addThemeVariants(ButtonVariant.PRIMARY);
        submit.addClassName("flight-add");
        form.add(origin, fighters, transporters, destination, submit, travel);
    }

    /** Main Flow step 4 and AF-1: no more ships than are left in the orbit. */
    private void cap(IntegerField field) {
        FlightOrbit orbit = origin.getValue();
        Integer value = field.getValue();
        int left = orbit == null ? 0 : field == fighters ? orbit.fightersLeft() : orbit.transportersLeft();
        if (value != null && value < 0) {
            field.setValue(0);
            return;
        }
        if (orbit != null && value != null && value > left) {
            field.setValue(left);
            field.setErrorMessage(Texts.t("orders.onlyLeft", left));
            field.setInvalid(true);
            field.setHelperText(null);
        } else {
            field.setInvalid(false);
            field.setHelperText(orbit == null ? null : Texts.t("orders.left", left));
        }
    }

    /** Main Flow step 3. */
    private void showTravel() {
        FlightDestination target = destination.getValue();
        travel.setText(target == null ? "" : Texts.t("orders.flights.travel", target.stage(), target.distance() + 1,
                target.arrivalTurn(turnNumber)));
    }

    private void submit() {
        if (origin.getValue() == null || destination.getValue() == null) {
            travel.setText(Texts.t("orders.flights.pickRoute"));
            return;
        }
        int fi = Objects.requireNonNullElse(fighters.getValue(), 0);
        int tr = Objects.requireNonNullElse(transporters.getValue(), 0);
        add.accept(new NewFlight(origin.getValue().planet(), destination.getValue().planet(), fi, tr));
    }

    /** After every change: the orbits, the orders, and the form with what is left. */
    void update(Flights flights) {
        orbits.removeAll();
        if (flights.orbits().isEmpty()) {
            orbits.add(muted(Texts.t(NO_SHIPS)));
            form.setVisible(false);
        }
        for (FlightOrbit orbit : flights.orbits()) {
            Span left = new Span(Texts.t("orders.flights.shipsLeft", orbit.fightersLeft(), orbit.transportersLeft()));
            left.addClassName(orbit.fightersLeft() + orbit.transportersLeft() == 0 ? "order-muted" : "order-ballot-value");
            Span total = new Span(Texts.t("orders.inOrbit", orbit.fighters(), orbit.transporters()));
            total.addClassName("flight-eta");
            orbits.add(row("flight-orbit", new Span(orbit.label()), total, left));
        }

        Integer selected = origin.getValue() == null ? null : origin.getValue().planet();
        origin.setItems(flights.orbits());
        flights.orbits().stream().filter(o -> Objects.equals(o.planet(), selected)).findFirst()
                .or(() -> flights.orbits().stream().findFirst()).ifPresent(origin::setValue);
        fighters.clear();
        transporters.clear();
        cap(fighters);
        cap(transporters);

        orders.removeAll();
        if (flights.orders().isEmpty()) {
            orders.add(muted(Texts.t(NO_FLIGHTS)));
        }
        for (FlightItem item : flights.orders()) {
            Span ships = new Span(item.ships());
            ships.addClassName("order-ballot-value");
            Span eta = new Span(Texts.t("orders.stageTurn", item.stage(), item.arrivalTurn()));
            eta.addClassName("flight-eta");
            Div row = row("flight-order", new Span(item.route()), ships, eta);
            if (editable) {
                Button drop = new Button(Texts.t("orders.remove"), e -> remove.accept(item.id()));
                drop.addThemeVariants(ButtonVariant.TERTIARY);
                drop.setAriaLabel(Texts.t("orders.flights.removeAria", item.route()));
                row.add(drop);
            }
            orders.add(row);
        }
    }

    private static Div row(String className, Span... parts) {
        Div row = new Div(parts);
        row.addClassName(className);
        return row;
    }

    private static H4 heading(String text) {
        H4 heading = new H4(text);
        heading.addClassName("flight-heading");
        return heading;
    }

    private static Paragraph muted(String text) {
        Paragraph paragraph = new Paragraph(text);
        paragraph.addClassName("order-muted");
        return paragraph;
    }
}
