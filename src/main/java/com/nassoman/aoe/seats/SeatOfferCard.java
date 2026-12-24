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

    static final String INTRO = "A seat has become free and you are next on the stand-by list. "
            + "You take the empire over as it is, with its full history.";

    /** @param answer called with true to accept, false to decline */
    public SeatOfferCard(SeatOffer offer, SerializableConsumer<Boolean> answer) {
        addClassName("seat-offer");
        add(new H2("A seat is offered to you"), new Paragraph(INTRO));

        DescriptionList facts = new DescriptionList();
        facts.addClassName("game-facts");
        fact(facts, "Game", offer.gameNumber() + ": " + offer.gameName());
        fact(facts, "Empire", "Player " + offer.playerNumber() + " · " + offer.rulerName()
                + (offer.empireName().isEmpty() ? "" : " · " + offer.empireName()));
        fact(facts, "Turn", offer.turnNumber() + ", orders due " + BrowserTime.format(offer.deadline()));
        if (offer.offeredAt() != null) {
            fact(facts, "Answer by", BrowserTime.format(offer.offeredAt().plus(SeatService.OFFER_VALIDITY)));
        }
        fact(facts, "Planets", String.valueOf(offer.planets()));
        fact(facts, "Ships", offer.fighters() + " FI · " + offer.transporters() + " TR");
        fact(facts, "Political points", String.valueOf(offer.politicalPoints()));
        if (offer.gnpPosition() != null) {
            fact(facts, "GNP position", offer.gnpPosition() + " of 8");
        }
        add(facts);

        Button accept = new Button("Accept seat", e -> answer.accept(true));
        accept.addThemeVariants(ButtonVariant.PRIMARY);
        Button decline = new Button("Decline", e -> {
            ConfirmDialog dialog = new ConfirmDialog("Decline the seat?", "The seat goes to the next stand-by player, "
                    + "and you move to the end of the stand-by list.", "Decline", confirmed -> answer.accept(false));
            dialog.setCancelable(true);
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
