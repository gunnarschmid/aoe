package com.nassoman.aoe.model.communication;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.Game;
import com.nassoman.aoe.model.game.GameTurn;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * An item of the Galactic Media. authorEmpire is visible only to the GM; recipientEmpire null = all empires.
 */
@Entity
@Table(name = "news_item")
public class NewsItem extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "game_id", nullable = false)
    private Game game;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "source", nullable = false, length = 15)
    private NewsSource source;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 20)
    private NewsCategory category;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "author_empire_id", nullable = true)
    private Empire authorEmpire;

    @Column(name = "signature", nullable = true, length = 50)
    private String signature;

    @Column(name = "body", nullable = false, columnDefinition = "text")
    private String body;

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "recipient_empire_id", nullable = true)
    private Empire recipientEmpire;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "review_status", nullable = false, length = 10)
    private ReviewStatus reviewStatus = ReviewStatus.PENDING;

    @Column(name = "rejection_reason", nullable = true, length = 255)
    private String rejectionReason;

    public NewsItem() {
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

    public NewsSource getSource() {
        return source;
    }

    public void setSource(NewsSource source) {
        this.source = source;
    }

    public NewsCategory getCategory() {
        return category;
    }

    public void setCategory(NewsCategory category) {
        this.category = category;
    }

    public Empire getAuthorEmpire() {
        return authorEmpire;
    }

    public void setAuthorEmpire(Empire authorEmpire) {
        this.authorEmpire = authorEmpire;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public Empire getRecipientEmpire() {
        return recipientEmpire;
    }

    public void setRecipientEmpire(Empire recipientEmpire) {
        this.recipientEmpire = recipientEmpire;
    }

    public ReviewStatus getReviewStatus() {
        return reviewStatus;
    }

    public void setReviewStatus(ReviewStatus reviewStatus) {
        this.reviewStatus = reviewStatus;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public void setRejectionReason(String rejectionReason) {
        this.rejectionReason = rejectionReason;
    }
}
