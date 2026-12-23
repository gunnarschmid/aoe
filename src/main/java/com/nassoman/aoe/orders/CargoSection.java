package com.nassoman.aoe.orders;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.function.SerializableConsumer;

import java.io.Serializable;
import java.util.List;
import java.util.Objects;

/**
 * The Cargo section of the order sheet (UC-015): where cargo can be loaded, a form that shows
 * the load, travel time, stock left and warnings before the order is added, and the cargo
 * orders so far. Every change is saved at once through the callbacks.
 */
class CargoSection extends Div {

    static final String HINT = "Cargo is loaded before production and before flights leave; each ship takes one TR. "
            + "It is unloaded after combat if the destination's owner has own FI in orbit there.";
    static final String NO_ORIGINS = "You have no planet with own FI and TR in orbit, so no cargo can be loaded.";
    static final String NO_CARGO = "No cargo ordered.";

    /** A new cargo order as entered in the form. */
    record NewCargo(int origin, String cargoType, int ships, int destination) implements Serializable {
    }

    private final boolean editable;
    private final SerializableConsumer<NewCargo> add;
    private final SerializableConsumer<Long> remove;
    private CargoPlan plan;

    private final Div origins = new Div();
    private final Div orders = new Div();
    private final ComboBox<CargoOrigin> origin = new ComboBox<>("From");
    private final ComboBox<CargoKind> kind = new ComboBox<>("Cargo");
    private final IntegerField ships = new IntegerField("Ships");
    private final ComboBox<FlightDestination> destination = new ComboBox<>("To");
    private final Div preview = new Div();
    private final Div form = new Div();

    CargoSection(CargoPlan plan, boolean editable, SerializableConsumer<NewCargo> add, SerializableConsumer<Long> remove) {
        this.editable = editable;
        this.add = add;
        this.remove = remove;
        addClassName("turn-report-section");
        addClassName("cargo-section");
        if (editable) {
            add(muted(OrderSheetView.AUTOSAVE + " " + HINT));
        }
        origins.addClassName("cargo-origins");
        orders.addClassName("cargo-orders");
        buildForm();
        add(heading("Where cargo can be loaded"), origins);
        if (editable) {
            add(form);
        }
        add(heading("Cargo orders"), orders);
        update(plan);
    }

    private void buildForm() {
        form.addClassName("cargo-form");
        origin.setItemLabelGenerator(CargoOrigin::label);
        origin.setPlaceholder("Planet");
        kind.setItemLabelGenerator(CargoKind::label);
        kind.setPlaceholder("Type");
        destination.setItemLabelGenerator(d -> d.label() + " · " + d.stage());
        destination.setPlaceholder("Planet");
        ships.setMin(1);
        ships.setPlaceholder("0");
        origin.addValueChangeListener(e -> {
            FlightDestination previous = destination.getValue();
            destination.setItems(e.getValue() == null ? List.of() : e.getValue().destinations());
            if (previous != null && e.getValue() != null) {
                e.getValue().destinations().stream().filter(d -> d.planet() == previous.planet()).findFirst()
                        .ifPresent(destination::setValue);
            }
            showPreview();
        });
        kind.addValueChangeListener(e -> showPreview());
        ships.addValueChangeListener(e -> showPreview());
        destination.addValueChangeListener(e -> showPreview());
        preview.addClassName("cargo-preview");
        Button submit = new Button("Add cargo", e -> submit());
        submit.addThemeVariants(ButtonVariant.PRIMARY);
        submit.addClassName("cargo-add");
        form.add(origin, kind, ships, destination, submit, preview);
    }

    /** Main Flow steps 3–4 and AF-1, before the order is saved. */
    private void showPreview() {
        preview.removeAll();
        CargoOrigin from = origin.getValue();
        CargoKind type = kind.getValue();
        if (from == null || type == null) {
            ships.setHelperText(null);
            return;
        }
        int most = plan.preview(new CargoRequest(null, from.planet(), type.code(), Integer.MAX_VALUE, 0)).loaded();
        ships.setHelperText("Up to " + most);
        int count = Objects.requireNonNullElse(ships.getValue(), 0);
        FlightDestination target = destination.getValue();
        if (count < 1 || target == null) {
            return;
        }
        CargoItem item = plan.preview(new CargoRequest(null, from.planet(), type.code(), count, target.planet()));
        Span load = new Span("Load " + item.load());
        load.addClassName("cargo-preview-load");
        preview.add(load, new Span("Travel " + item.stage() + ", arrives with turn " + item.arrivalTurn()),
                new Span("Left at " + from.label() + ": " + item.left() + " " + type.unit()));
        if (!item.warnings().isEmpty()) {
            preview.add(warnings(item.warnings()));
        }
    }

    private void submit() {
        int count = Objects.requireNonNullElse(ships.getValue(), 0);
        if (origin.getValue() == null || kind.getValue() == null || destination.getValue() == null || count < 1) {
            preview.removeAll();
            preview.add(new Span("Pick where the cargo is loaded, what, how many ships and where it goes."));
            return;
        }
        add.accept(new NewCargo(origin.getValue().planet(), kind.getValue().code(), count, destination.getValue().planet()));
    }

    /** After every change: the origins with TR left, the orders, and the form. */
    void update(CargoPlan plan) {
        this.plan = plan;
        origins.removeAll();
        if (plan.origins().isEmpty()) {
            origins.add(muted(NO_ORIGINS));
            form.setVisible(false);
        }
        for (CargoOrigin o : plan.origins()) {
            int left = plan.transportersLeft(o.planet());
            Span total = new Span(o.fighters() + " FI · " + o.transporters() + " TR in orbit");
            total.addClassName("flight-eta");
            Span free = new Span(left + " TR left");
            free.addClassName(left == 0 ? "order-muted" : "order-ballot-value");
            origins.add(row("cargo-origin", new Span(o.label()), total, free));
        }

        Integer selected = origin.getValue() == null ? null : origin.getValue().planet();
        origin.setItems(plan.origins());
        plan.origins().stream().filter(o -> Objects.equals(o.planet(), selected)).findFirst()
                .or(() -> plan.origins().stream().findFirst()).ifPresent(origin::setValue);
        String selectedKind = kind.getValue() == null ? null : kind.getValue().code();
        kind.setItems(plan.kinds());
        plan.kinds().stream().filter(k -> k.code().equals(selectedKind)).findFirst().ifPresent(kind::setValue);
        ships.clear();
        showPreview();

        orders.removeAll();
        if (plan.orders().isEmpty()) {
            orders.add(muted(NO_CARGO));
        }
        for (CargoItem item : plan.orders()) {
            Span route = new Span(item.route());
            Span notation = new Span(item.notation());
            notation.addClassName("flight-eta");
            Div what = new Div(route, notation);
            what.addClassName("cargo-order-route");
            Span load = new Span(item.load());
            load.addClassName(item.loaded() == 0 ? "order-muted" : "order-ballot-value");
            Span eta = new Span(item.stage() + " · turn " + item.arrivalTurn());
            eta.addClassName("flight-eta");
            Div row = new Div(what, load, eta);
            row.addClassName("cargo-order");
            if (editable) {
                Button drop = new Button("Remove", e -> remove.accept(item.id()));
                drop.addThemeVariants(ButtonVariant.TERTIARY);
                drop.setAriaLabel("Remove cargo " + item.notation());
                row.add(drop);
            }
            if (!item.warnings().isEmpty()) {
                row.add(warnings(item.warnings()));
            }
            orders.add(row);
        }
    }

    private static UnorderedList warnings(List<String> texts) {
        UnorderedList list = new UnorderedList();
        list.addClassName("cargo-warnings");
        texts.forEach(t -> {
            ListItem item = new ListItem(t);
            item.addClassName("order-issue-warning");
            list.add(item);
        });
        return list;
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
