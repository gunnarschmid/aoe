package com.nassoman.aoe.repository.communication;

import com.nassoman.aoe.model.communication.NewsItem;
import com.nassoman.aoe.model.communication.ReviewStatus;
import com.nassoman.aoe.model.game.GameTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Galactic Media items.
 */
public interface NewsItemRepository extends JpaRepository<NewsItem, Long> {

    List<NewsItem> findByTurnOrderById(GameTurn turn);

    List<NewsItem> findByTurnAndReviewStatusOrderById(GameTurn turn, ReviewStatus reviewStatus);
}
