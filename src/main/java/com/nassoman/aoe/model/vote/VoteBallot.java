package com.nassoman.aoe.model.vote;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.orders.OrderSheet;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One empire's ballot in a vote, part of its order sheet.
 */
@Entity
@Table(name = "vote_ballot")
public class VoteBallot extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_sheet_id", nullable = false)
    private OrderSheet orderSheet;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vote_id", nullable = false)
    private Vote vote;

    @Column(name = "ballot_value", nullable = false)
    private int ballotValue;

    public VoteBallot() {
        // id is assigned by the database on persist
    }

    public OrderSheet getOrderSheet() {
        return orderSheet;
    }

    public void setOrderSheet(OrderSheet orderSheet) {
        this.orderSheet = orderSheet;
    }

    public Vote getVote() {
        return vote;
    }

    public void setVote(Vote vote) {
        this.vote = vote;
    }

    public int getBallotValue() {
        return ballotValue;
    }

    public void setBallotValue(int ballotValue) {
        this.ballotValue = ballotValue;
    }
}
