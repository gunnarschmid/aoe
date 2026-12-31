package com.nassoman.aoe.seats;

import com.nassoman.aoe.ui.BrowserTime;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.confirmdialog.ConfirmDialog;
import com.vaadin.flow.component.html.DescriptionList;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.function.SerializableConsumer;

/**
 * A seat offered to a stand-by player (UC-024 Main Flow step 5, AF-2): the empire's situation
 * and "Accept" / "Decline".
 */
public class SeatOfferCard extends Div {

    /** Text key (UC-036). */
    static final String INTRO = "seats.offer.intro";

    /** @param answer called with true to accept, false to decline */
    public SeatOfferCard(SeatOffer offer, SerializableConsumer<Boolean> answer) {
        addClassName("seat-offer");
        add(new H2(getTranslation("seats.offer.heading")), new Paragraph(getTranslation(INTRO)));

        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, getTranslation("seats.offer.game"), offer.gameNumber() + ": " + offer.gameName());
        String empire = getTranslation("seats.offer.player", offer.playerNumber(), offer.rulerName());
        fact(facts, getTranslation("seats.offer.empire"), empire + (offer.empireName().isEmpty() ? "" : " · " + offer.empireName()));
        fact(facts, getTranslation("seats.offer.turn"),
                getTranslation("seats.offer.turnDue", offer.turnNumber(), BrowserTime.format(offer.deadline())));
        if (offer.offeredAt() != null) {
            fact(facts, getTranslation("seats.offer.answerBy"), BrowserTime.format(offer.offeredAt().plus(SeatService.OFFER_VALIDITY)));
        }
        fact(facts, getTranslation("seats.offer.planets"), String.valueOf(offer.planets()));
        fact(facts, getTranslation("seats.offer.ships"), offer.fighters() + " FI · " + offer.transporters() + " TR");
        fact(facts, getTranslation("seats.offer.politicalPoints"), String.valueOf(offer.politicalPoints()));
        if (offer.gnpPosition() != null) {
            fact(facts, getTranslation("seats.offer.gnpPosition"), getTranslation("seats.offer.gnpOf", offer.gnpPosition()));
        }
        add(facts);

        Button accept = new Button(getTranslation("seats.offer.accept"), e -> answer.accept(true));
        accept.addThemeVariants(ButtonVariant.PRIMARY);
        Button decline = new Button(getTranslation("seats.offer.decline"), e -> {
            ConfirmDialog dialog = new ConfirmDialog(getTranslation("seats.offer.declineTitle"),
                    getTranslation("seats.offer.declineText"), getTranslation("seats.offer.decline"),
                    confirmed -> answer.accept(false));
            dialog.setCancelable(true);
            dialog.setCancelText(getTranslation("seats.cancel"));
            dialog.open();
        });
        Div actions = new Div(accept, decline);
        actions.addClassName("public-page-actions");
        add(actions);
    }

    private static void fact(DescriptionList list, String term, String value) {
        list.add(new DescriptionList.Term(term), new DescriptionList.Description(value));
    }
}
