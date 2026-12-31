package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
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

    static final String PRESS_REJECTED = "orders.review.pressRejected";
    static final String NAME_REJECTED = "orders.review.nameRejected";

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
                .ifPresent(reason -> issues.add(OrderIssue.warning(OrderSection.PRESS, Texts.t(PRESS_REJECTED, withStop(reason)))));
        sheet.stream().flatMap(s -> s.getRenameOrders().stream()).filter(RenameOrder::isRejected)
                .forEach(r -> issues.add(OrderIssue.warning(OrderSection.SPECIAL, Texts.t(NAME_REJECTED, r.getNewName(), what(r)))));
        return issues;
    }

    static String what(RenameOrder rename) {
        return rename.getTarget() == RenameTarget.RULER ? Texts.t("orders.review.yourRuler")
                : rename.getTarget() == RenameTarget.EMPIRE ? Texts.t("orders.review.yourEmpire")
                : Texts.t("orders.review.planet", rename.getPlanetNumber());
    }

    private static String withStop(String text) {
        return text.endsWith(".") || text.endsWith("!") || text.endsWith("?") ? text : text + ".";
    }
}
