package com.nassoman.aoe.model.communication;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A secret message between two empires, delivered with the next report or immediately if express (UC-018).
 */
@Entity
@Table(name = "secret_message")
public class SecretMessage extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_empire_id", nullable = false)
    private Empire senderEmpire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_empire_id", nullable = false)
    private Empire recipientEmpire;

    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @Column(name = "is_express", nullable = false)
    private boolean express = false;

    @Column(name = "show_sender", nullable = false)
    private boolean showSender = true;

    @Column(name = "delivered_at", nullable = true)
    private Instant deliveredAt;

    public SecretMessage() {
        // id is assigned by the database on persist
    }

    public Game getGame() {
        return game;
    }

    public void setGame(Game game) {
        this.game = game;
    }

    public GameTurn getTurn() {
        return turn;
    }

    public void setTurn(GameTurn turn) {
        this.turn = turn;
    }

    public Empire getSenderEmpire() {
        return senderEmpire;
    }

    public void setSenderEmpire(Empire senderEmpire) {
        this.senderEmpire = senderEmpire;
    }

    public Empire getRecipientEmpire() {
        return recipientEmpire;
    }

    public void setRecipientEmpire(Empire recipientEmpire) {
        this.recipientEmpire = recipientEmpire;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public boolean isExpress() {
        return express;
    }

    public void setExpress(boolean express) {
        this.express = express;
    }

    public boolean isShowSender() {
        return showSender;
    }

    public void setShowSender(boolean showSender) {
        this.showSender = showSender;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public void setDeliveredAt(Instant deliveredAt) {
        this.deliveredAt = deliveredAt;
    }
}
