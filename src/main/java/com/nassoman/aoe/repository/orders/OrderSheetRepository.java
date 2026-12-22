package com.nassoman.aoe.repository.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.OrderSheetStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Order sheets. Order rows are saved through their order sheet (cascade).
 */
public interface OrderSheetRepository extends JpaRepository<OrderSheet, Long> {

    Optional<OrderSheet> findByEmpireAndTurn(Empire empire, GameTurn turn);

    List<OrderSheet> findByTurn(GameTurn turn);

    List<OrderSheet> findByTurnAndStatus(GameTurn turn, OrderSheetStatus status);

    List<OrderSheet> findByEmpireOrderByTurnTurnNumber(Empire empire);
}
