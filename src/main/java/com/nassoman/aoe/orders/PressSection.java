package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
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

    static final String PRESS_HINT = "orders.press.pressHint";
    static final String MESSAGES_HINT = "orders.press.messagesHint";
    static final String NO_MESSAGES = "orders.press.noMessages";

    /** Callbacks to the order sheet service. */
    interface Actions extends Serializable {
        void savePress(String body, String signature);

        void send(int recipient, String body, boolean showSender, boolean express);

        void remove(long messageId);
    }

    private final boolean editable;
    private final Actions actions;
    private PressOrders orders;

    private final TextArea press = new TextArea(Texts.t("orders.press.press"));
    private final TextField signature = new TextField(Texts.t("orders.press.signature"));
    private final Span lineCounter = new Span();
    private final Span pressStatus = new Span();
    private final Button savePress = new Button(Texts.t("orders.press.save"));
    private final Button removePress = new Button(Texts.t("orders.press.remove"));

    private final ComboBox<PressOrders.Recipient> recipient = new ComboBox<>(Texts.t("orders.to"));
    private final TextArea message = new TextArea(Texts.t("orders.press.message"));
    private final Checkbox showSender = new Checkbox(Texts.t("orders.press.showName"));
    private final Checkbox express = new Checkbox(Texts.t("orders.press.express"));
    private final Button send = new Button(Texts.t("orders.press.send"));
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
        return block(Texts.t("orders.press.pressTitle"),
                muted(Texts.t(PRESS_HINT, PressOrders.MAX_LINES, PressOrders.LINE_WIDTH)), press, signature, buttons);
    }

    private Div messagesBlock() {
        recipient.setItemLabelGenerator(PressOrders.Recipient::label);
        recipient.setPlaceholder(Texts.t("orders.press.empire"));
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
        return block(Texts.t("orders.press.secretMessages"), muted(Texts.t(MESSAGES_HINT)), sent, form);
    }

    /** Main Flow step 2 and AF-1: the counter, and no saving beyond 8 lines. */
    private void showPress() {
        int lines = PressOrders.lines(press.getValue());
        boolean tooLong = lines > PressOrders.MAX_LINES;
        lineCounter.setText(Texts.t("orders.press.lines", lines, PressOrders.MAX_LINES));
        lineCounter.getElement().getClassList().set("order-issue-error", tooLong);
        press.setInvalid(tooLong);
        press.setErrorMessage(tooLong ? Texts.t("orders.press.shorten", PressOrders.MAX_LINES) : null);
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
        pressStatus.setText(orders.hasPress() ? Texts.t("orders.press.saved") : "");
        showPress();

        recipient.setItems(orders.recipients());
        recipient.clear();
        message.clear();
        showSender.setValue(true);
        express.setValue(false);
        showSend();

        sent.removeAll();
        if (orders.sent().isEmpty()) {
            sent.add(muted(Texts.t(NO_MESSAGES)));
        }
        for (PressOrders.MessageItem item : orders.sent()) {
            Span state = new Span(Texts.t(item.express() ? "orders.press.expressDelivered" : "orders.press.queued"));
            state.addClassName("order-ballot-value");
            Div head = new Div(new Span(Texts.t(item.showSender() ? "orders.press.to" : "orders.press.toAnonymous", item.other())), state);
            head.addClassName("press-message-head");
            Paragraph body = new Paragraph(item.body());
            body.addClassName("press-message-body");
            Div text = new Div(head, body);
            text.addClassName("special-item-text");
            Div row = new Div(text);
            row.addClassName("special-item");
            row.addClassName("press-item");
            if (editable && !item.delivered()) {
                Button drop = new Button(Texts.t("orders.remove"), e -> actions.remove(item.id()));
                drop.addThemeVariants(ButtonVariant.TERTIARY);
                drop.setAriaLabel(Texts.t("orders.press.removeAria", item.other()));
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
                Div text = new Div(new Span(Texts.t("orders.press.expressFrom", item.other())), body);
                text.addClassName("special-item-text");
                Div row = new Div(text);
                row.addClassName("special-item");
                row.addClassName("press-item");
                list.add(row);
            }
            received.add(block(Texts.t("orders.press.received"), list));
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
