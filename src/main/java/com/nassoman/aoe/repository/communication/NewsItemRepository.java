package com.nassoman.aoe.repository.communication;

import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.NewsSource;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Galactic Media items.
 */
public interface NewsItemRepository extends JpaRepository<NewsItem, Long> {

    List<NewsItem> findByTurnOrderById(GameTurn turn);

    List<NewsItem> findByTurnAndReviewStatusOrderById(GameTurn turn, ReviewStatus reviewStatus);

    List<NewsItem> findByTurnAndSourceAndReviewStatus(GameTurn turn, NewsSource source, ReviewStatus reviewStatus);

    Optional<NewsItem> findByTurnAndAuthorEmpireAndSource(GameTurn turn, Empire authorEmpire, NewsSource source);
}
