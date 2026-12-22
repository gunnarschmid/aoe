package com.nassoman.aoe.repository.communication;

import com.nassoman.aoe.model.communication.SecretMessage;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Secret messages between empires.
 */
public interface SecretMessageRepository extends JpaRepository<SecretMessage, Long> {

    List<SecretMessage> findByTurnAndRecipientEmpireOrderById(GameTurn turn, Empire recipientEmpire);

    List<SecretMessage> findByTurnAndSenderEmpireOrderById(GameTurn turn, Empire senderEmpire);

    List<SecretMessage> findByRecipientEmpireAndDeliveredAtIsNotNullOrderByDeliveredAt(Empire recipientEmpire);

    List<SecretMessage> findByTurnAndDeliveredAtIsNull(GameTurn turn);
}
