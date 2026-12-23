package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.orders.RenameOrder;
import com.nassoman.aoe.model.orders.RenameTarget;
import com.nassoman.aoe.repository.communication.NewsItemRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * UC-025: the author learns privately that the game master rejected their press (AF-1) or a
 * new name (AF-2). These are warnings: the rest of the sheet still counts.
 */
@Component
class MediaReviewCheck implements OrderCheck {

    static final String PRESS_REJECTED = "The game master rejected your press: %s It is not published unless you change it.";
    static final String NAME_REJECTED = "The game master rejected the name \"%s\" for %s; the previous name stays.";

    private final NewsItemRepository news;

    MediaReviewCheck(NewsItemRepository news) {
        this.news = news;
    }

    @Override
    public List<OrderIssue> check(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        List<OrderIssue> issues = new ArrayList<>();
        news.findByTurnAndAuthorEmpireAndSource(turn, empire, NewsSource.PLAYER)
                .filter(item -> item.getReviewStatus() == ReviewStatus.REJECTED)
                .map(NewsItem::getRejectionReason)
                .ifPresent(reason -> issues.add(OrderIssue.warning(OrderSection.PRESS, PRESS_REJECTED.formatted(withStop(reason)))));
        sheet.stream().flatMap(s -> s.getRenameOrders().stream()).filter(RenameOrder::isRejected)
                .forEach(r -> issues.add(OrderIssue.warning(OrderSection.SPECIAL, NAME_REJECTED.formatted(r.getNewName(), what(r)))));
        return issues;
    }

    static String what(RenameOrder rename) {
        return rename.getTarget() == RenameTarget.RULER ? "your ruler"
                : rename.getTarget() == RenameTarget.EMPIRE ? "your empire" : "planet " + rename.getPlanetNumber();
    }

    private static String withStop(String text) {
        return text.endsWith(".") || text.endsWith("!") || text.endsWith("?") ? text : text + ".";
    }
}
