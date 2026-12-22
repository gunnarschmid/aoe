package com.nassoman.aoe.model.orders;

import com.nassoman.aoe.model.common.AbstractEntity;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.vote.VoteBallot;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * An empire's orders (Befehlsblatt) for one turn; editable until the deadline (UC-006).
 */
@Entity
@Table(name = "order_sheet")
public class OrderSheet extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empire_id", nullable = false)
    private Empire empire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "turn_id", nullable = false)
    private GameTurn turn;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 10)
    private OrderSheetStatus status;

    @Column(name = "submitted_at", nullable = true)
    private Instant submittedAt;

    @Column(name = "game_length_vote", nullable = true)
    private Integer gameLengthVote;

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProductionOrder> productionOrders = new ArrayList<>();

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<FlightOrder> flightOrders = new ArrayList<>();

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CargoOrder> cargoOrders = new ArrayList<>();

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RelationOrder> relationOrders = new ArrayList<>();

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<RenameOrder> renameOrders = new ArrayList<>();

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PoliticalPointsOrder> politicalPointsOrders = new ArrayList<>();

    @OneToMany(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<VoteBallot> voteBallots = new ArrayList<>();

    @OneToOne(mappedBy = "orderSheet", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private HomePlanetOrder homePlanetOrder;

    public OrderSheet() {
        // id is assigned by the database on persist
    }

    public Empire getEmpire() {
        return empire;
    }

    public void setEmpire(Empire empire) {
        this.empire = empire;
    }

    public GameTurn getTurn() {
        return turn;
    }

    public void setTurn(GameTurn turn) {
        this.turn = turn;
    }

    public OrderSheetStatus getStatus() {
        return status;
    }

    public void setStatus(OrderSheetStatus status) {
        this.status = status;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(Instant submittedAt) {
        this.submittedAt = submittedAt;
    }

    public Integer getGameLengthVote() {
        return gameLengthVote;
    }

    public void setGameLengthVote(Integer gameLengthVote) {
        this.gameLengthVote = gameLengthVote;
    }

    public List<ProductionOrder> getProductionOrders() {
        return Collections.unmodifiableList(productionOrders);
    }

    public void addProductionOrder(ProductionOrder productionOrder) {
        productionOrder.setOrderSheet(this);
        productionOrders.add(productionOrder);
    }

    public void removeProductionOrder(ProductionOrder productionOrder) {
        productionOrders.remove(productionOrder);
        productionOrder.setOrderSheet(null);
    }

    public List<FlightOrder> getFlightOrders() {
        return Collections.unmodifiableList(flightOrders);
    }

    public void addFlightOrder(FlightOrder flightOrder) {
        flightOrder.setOrderSheet(this);
        flightOrders.add(flightOrder);
    }

    public void removeFlightOrder(FlightOrder flightOrder) {
        flightOrders.remove(flightOrder);
        flightOrder.setOrderSheet(null);
    }

    public List<CargoOrder> getCargoOrders() {
        return Collections.unmodifiableList(cargoOrders);
    }

    public void addCargoOrder(CargoOrder cargoOrder) {
        cargoOrder.setOrderSheet(this);
        cargoOrders.add(cargoOrder);
    }

    public void removeCargoOrder(CargoOrder cargoOrder) {
        cargoOrders.remove(cargoOrder);
        cargoOrder.setOrderSheet(null);
    }

    public List<RelationOrder> getRelationOrders() {
        return Collections.unmodifiableList(relationOrders);
    }

    public void addRelationOrder(RelationOrder relationOrder) {
        relationOrder.setOrderSheet(this);
        relationOrders.add(relationOrder);
    }

    public void removeRelationOrder(RelationOrder relationOrder) {
        relationOrders.remove(relationOrder);
        relationOrder.setOrderSheet(null);
    }

    public List<RenameOrder> getRenameOrders() {
        return Collections.unmodifiableList(renameOrders);
    }

    public void addRenameOrder(RenameOrder renameOrder) {
        renameOrder.setOrderSheet(this);
        renameOrders.add(renameOrder);
    }

    public void removeRenameOrder(RenameOrder renameOrder) {
        renameOrders.remove(renameOrder);
        renameOrder.setOrderSheet(null);
    }

    public List<PoliticalPointsOrder> getPoliticalPointsOrders() {
        return Collections.unmodifiableList(politicalPointsOrders);
    }

    public void addPoliticalPointsOrder(PoliticalPointsOrder politicalPointsOrder) {
        politicalPointsOrder.setOrderSheet(this);
        politicalPointsOrders.add(politicalPointsOrder);
    }

    public void removePoliticalPointsOrder(PoliticalPointsOrder politicalPointsOrder) {
        politicalPointsOrders.remove(politicalPointsOrder);
        politicalPointsOrder.setOrderSheet(null);
    }

    public List<VoteBallot> getVoteBallots() {
        return Collections.unmodifiableList(voteBallots);
    }

    public void addVoteBallot(VoteBallot voteBallot) {
        voteBallot.setOrderSheet(this);
        voteBallots.add(voteBallot);
    }

    public void removeVoteBallot(VoteBallot voteBallot) {
        voteBallots.remove(voteBallot);
        voteBallot.setOrderSheet(null);
    }

    public HomePlanetOrder getHomePlanetOrder() {
        return homePlanetOrder;
    }

    public void setHomePlanetOrder(HomePlanetOrder homePlanetOrder) {
        if (this.homePlanetOrder != null) {
            this.homePlanetOrder.setOrderSheet(null);
        }
        this.homePlanetOrder = homePlanetOrder;
        if (homePlanetOrder != null) {
            homePlanetOrder.setOrderSheet(this);
        }
    }
}
