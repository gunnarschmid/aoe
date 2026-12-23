package com.nassoman.aoe.orders;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;

import java.io.Serializable;
import java.util.Objects;

/**
 * The Press & messages section of the order sheet (UC-018): press for the Galactic Media with
 * a line counter, secret messages to other empires, and the express messages received this turn.
 */
class PressSection extends Div {

    static final String PRESS_HINT = "Plain text, at most " + PressOrders.MAX_LINES + " lines of "
            + PressOrders.LINE_WIDTH + " characters. Sign it with your name or a pseudonym: only the GM "
            + "learns which empire wrote it. It appears in the Galactic Media of the next report.";
    static final String MESSAGES_HINT = "Messages come with the next turn report. Express messages are "
            + "delivered at once and cannot be taken back.";
    static final String NO_MESSAGES = "No messages written this turn.";

    /** Callbacks to the order sheet service. */
    interface Actions extends Serializable {
        void savePress(String body, String signature);

        void send(int recipient, String body, boolean showSender, boolean express);

        void remove(long messageId);
    }

    private final boolean editable;
    private final Actions actions;
    private PressOrders orders;

    private final TextArea press = new TextArea("Press");
    private final TextField signature = new TextField("Signature");
    private final Span lineCounter = new Span();
    private final Span pressStatus = new Span();
    private final Button savePress = new Button("Save press");
    private final Button removePress = new Button("Remove press");

    private final ComboBox<PressOrders.Recipient> recipient = new ComboBox<>("To");
    private final TextArea message = new TextArea("Message");
    private final Checkbox showSender = new Checkbox("Show my name");
    private final Checkbox express = new Checkbox("Express: deliver at once");
    private final Button send = new Button("Send");
    private final Div sent = new Div();
    private final Div received = new Div();

    PressSection(PressOrders orders, boolean editable, Actions actions) {
        this.editable = editable;
        this.actions = actions;
        addClassName("turn-report-section");
        addClassName("special-section");
        addClassName("press-section");
        add(pressBlock(), messagesBlock(), received);
        update(orders);
    }

    private Div pressBlock() {
        press.addClassName("press-text");
        press.setValueChangeMode(ValueChangeMode.LAZY);
        press.setReadOnly(!editable);
        press.addValueChangeListener(e -> showPress());
        signature.setMaxLength(PressOrders.MAX_SIGNATURE);
        signature.setReadOnly(!editable);
        signature.setValueChangeMode(ValueChangeMode.LAZY);
        signature.addValueChangeListener(e -> showPress());
        lineCounter.addClassName("special-counter");
        lineCounter.addClassName("press-lines");
        pressStatus.addClassName("special-hint");
        savePress.addThemeVariants(ButtonVariant.PRIMARY);
        savePress.addClickListener(e -> actions.savePress(press.getValue(), signature.getValue()));
        removePress.addThemeVariants(ButtonVariant.TERTIARY);
        removePress.addClickListener(e -> actions.savePress("", signature.getValue()));
        Div buttons = new Div(savePress, removePress, pressStatus);
        buttons.addClassName("press-buttons");
        buttons.setVisible(editable);
        press.setHelperComponent(lineCounter);
        return block("Press for the Galactic Media", muted(PRESS_HINT), press, signature, buttons);
    }

    private Div messagesBlock() {
        recipient.setItemLabelGenerator(PressOrders.Recipient::label);
        recipient.setPlaceholder("Empire");
        message.setMaxLength(PressOrders.MAX_MESSAGE);
        message.addClassName("press-message");
        message.setValueChangeMode(ValueChangeMode.LAZY);
        message.addValueChangeListener(e -> showSend());
        recipient.addValueChangeListener(e -> showSend());
        send.addThemeVariants(ButtonVariant.PRIMARY);
        send.addClickListener(e -> actions.send(recipient.getValue().playerNumber(), message.getValue(),
                showSender.getValue(), express.getValue()));
        Div toggles = new Div(showSender, express, send);
        toggles.addClassName("press-toggles");
        Div form = new Div(recipient, message, toggles);
        form.addClassName("special-form");
        form.addClassName("press-form");
        form.setVisible(editable);
        sent.addClassName("special-list");
        return block("Secret messages", muted(MESSAGES_HINT), sent, form);
    }

    /** Main Flow step 2 and AF-1: the counter, and no saving beyond 8 lines. */
    private void showPress() {
        int lines = PressOrders.lines(press.getValue());
        boolean tooLong = lines > PressOrders.MAX_LINES;
        lineCounter.setText(lines + " of " + PressOrders.MAX_LINES + " lines");
        lineCounter.getElement().getClassList().set("order-issue-error", tooLong);
        press.setInvalid(tooLong);
        press.setErrorMessage(tooLong ? "Shorten the text to " + PressOrders.MAX_LINES + " lines." : null);
        boolean changed = !press.getValue().stripTrailing().equals(orders.body())
                || orders.hasPress() && !signature.getValue().strip().equals(Objects.requireNonNullElse(orders.signature(), ""));
        savePress.setEnabled(!tooLong && changed && !press.getValue().isBlank());
        removePress.setVisible(orders.hasPress());
    }

    private void showSend() {
        send.setEnabled(recipient.getValue() != null && !message.getValue().isBlank());
    }

    void update(PressOrders orders) {
        this.orders = orders;
        press.setValue(orders.body());
        signature.setValue(Objects.requireNonNullElse(orders.signature(), ""));
        pressStatus.setText(orders.hasPress() ? "Saved. Published with the next report." : "");
        showPress();

        recipient.setItems(orders.recipients());
        recipient.clear();
        message.clear();
        showSender.setValue(true);
        express.setValue(false);
        showSend();

        sent.removeAll();
        if (orders.sent().isEmpty()) {
            sent.add(muted(NO_MESSAGES));
        }
        for (PressOrders.MessageItem item : orders.sent()) {
            Span state = new Span(item.express() ? "Express, delivered" : "Queued");
            state.addClassName("order-ballot-value");
            Div head = new Div(new Span("To " + item.other() + (item.showSender() ? "" : " · anonymous")), state);
            head.addClassName("press-message-head");
            Paragraph body = new Paragraph(item.body());
            body.addClassName("press-message-body");
            Div text = new Div(head, body);
            text.addClassName("special-item-text");
            Div row = new Div(text);
            row.addClassName("special-item");
            row.addClassName("press-item");
            if (editable && !item.delivered()) {
                Button drop = new Button("Remove", e -> actions.remove(item.id()));
                drop.addThemeVariants(ButtonVariant.TERTIARY);
                drop.setAriaLabel("Remove message to " + item.other());
                row.add(drop);
            }
            sent.add(row);
        }

        received.removeAll();
        received.setVisible(!orders.received().isEmpty()); // AF-2: express messages are visible at once
        if (!orders.received().isEmpty()) {
            Div list = new Div();
            list.addClassName("special-list");
            for (PressOrders.MessageItem item : orders.received()) {
                Paragraph body = new Paragraph(item.body());
                body.addClassName("press-message-body");
                Div text = new Div(new Span("Express · From " + item.other()), body);
                text.addClassName("special-item-text");
                Div row = new Div(text);
                row.addClassName("special-item");
                row.addClassName("press-item");
                list.add(row);
            }
            received.add(block("Express messages received", list));
        }
    }

    private static Div block(String title, Component... content) {
        H4 heading = new H4(title);
        heading.addClassName("flight-heading");
        Div block = new Div(heading);
        block.add(content);
        block.addClassName("special-block");
        return block;
    }

    private static Paragraph muted(String text) {
        Paragraph paragraph = new Paragraph(text);
        paragraph.addClassName("order-muted");
        return paragraph;
    }
}
