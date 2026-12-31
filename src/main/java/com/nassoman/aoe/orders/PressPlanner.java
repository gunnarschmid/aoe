package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.SecretMessage;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.EmpireStatus;
import com.nassoman.aoe.model.game.EmpireTurnState;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import com.nassoman.aoe.repository.communication.SecretMessageRepository;
import com.nassoman.aoe.repository.game.EmpireRepository;
import com.nassoman.aoe.repository.game.EmpireTurnStateRepository;
import com.nassoman.aoe.repository.game.GameTurnRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The Press & messages section of an empire in a turn (UC-018), with rulers' names from the previous turn. */
@Component
class PressPlanner {

    static final String UNKNOWN_SENDER = "orders.press.unknownSender";

    private final GameTurnRepository turns;
    private final EmpireRepository empires;
    private final EmpireTurnStateRepository empireStates;
    private final NewsItemRepository news;
    private final SecretMessageRepository messages;

    PressPlanner(GameTurnRepository turns, EmpireRepository empires, EmpireTurnStateRepository empireStates,
                 NewsItemRepository news, SecretMessageRepository messages) {
        this.turns = turns;
        this.empires = empires;
        this.empireStates = empireStates;
        this.news = news;
        this.messages = messages;
    }

    PressOrders of(Empire empire, GameTurn turn) {
        Map<Integer, String> rulers = rulers(empire, turn);
        Optional<NewsItem> press = press(empire, turn);
        List<PressOrders.Recipient> recipients = empires.findByGameOrderByPlayerNumber(empire.getGame()).stream()
                .filter(e -> e.getStatus() == EmpireStatus.ACTIVE && !e.getId().equals(empire.getId()))
                .map(e -> new PressOrders.Recipient(e.getPlayerNumber(), ruler(rulers, e))).toList();
        List<PressOrders.MessageItem> sent = messages.findByTurnAndSenderEmpireOrderById(turn, empire).stream()
                .map(m -> item(m, m.getRecipientEmpire().getPlayerNumber() + " " + ruler(rulers, m.getRecipientEmpire())))
                .toList();
        List<PressOrders.MessageItem> received = messages.findByTurnAndRecipientEmpireOrderById(turn, empire).stream()
                .filter(m -> m.getDeliveredAt() != null)
                .map(m -> item(m, m.isShowSender() ? ruler(rulers, m.getSenderEmpire()) : Texts.t(UNKNOWN_SENDER))).toList();
        return new PressOrders(press.map(NewsItem::getBody).orElse(""),
                press.map(NewsItem::getSignature).orElse(ruler(rulers, empire)), recipients, sent, received);
    }

    Optional<NewsItem> press(Empire empire, GameTurn turn) {
        return news.findByTurnAndAuthorEmpireAndSource(turn, empire, NewsSource.PLAYER);
    }

    /** The rulers' names at the end of the previous turn, by player number. */
    Map<Integer, String> rulers(Empire empire, GameTurn turn) {
        Map<Integer, String> rulers = new HashMap<>();
        turns.findByGameAndTurnNumber(empire.getGame(), turn.getTurnNumber() - 1).ifPresent(previous ->
                empireStates.findByTurn(previous).forEach(s -> rulers.put(s.getEmpire().getPlayerNumber(), s.getRulerName())));
        return rulers;
    }

    static String ruler(Map<Integer, String> rulers, Empire empire) {
        return rulers.getOrDefault(empire.getPlayerNumber(), Texts.t("orders.ruler", empire.getPlayerNumber()));
    }

    private static PressOrders.MessageItem item(SecretMessage m, String other) {
        return new PressOrders.MessageItem(m.getId(), other, m.getBody(), m.isExpress(), m.isShowSender(),
                m.getDeliveredAt() != null);
    }
}
