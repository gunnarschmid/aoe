package com.nassoman.aoe.orders;

import com.nassoman.aoe.model.game.Empire;
import com.nassoman.aoe.model.game.GameTurn;
import com.nassoman.aoe.model.orders.OrderSheet;
import com.nassoman.aoe.model.vote.Vote;
import com.nassoman.aoe.model.vote.VoteBallot;
import com.nassoman.aoe.model.vote.VoteStatus;
import com.nassoman.aoe.model.vote.VoteType;
import com.nassoman.aoe.repository.vote.VoteRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Votes section (UC-019): a missing ballot is only a warning, since it is simply not
 * counted (UC-019 AF-3); a ballot outside the range is an error.
 */
@Component
class VoteCheck implements OrderCheck {

    static final String NO_GAME_LENGTH = "You have not voted on the game length. Without a ballot your vote is not counted.";
    static final String NO_RULE_BALLOT = "You have not voted on the rule question \"%s\".";
    static final String OUT_OF_RANGE = "Your ballot on \"%s\" must be between %d and %d.";

    private final VoteRepository votes;

    VoteCheck(VoteRepository votes) {
        this.votes = votes;
    }

    @Override
    public List<OrderIssue> check(Empire empire, GameTurn turn, Optional<OrderSheet> sheet) {
        List<OrderIssue> issues = new ArrayList<>();
        for (Vote vote : votes.findByGameAndStatus(empire.getGame(), VoteStatus.OPEN)) {
            Optional<VoteBallot> ballot = sheet.stream().flatMap(s -> s.getVoteBallots().stream())
                    .filter(b -> b.getVote().getId().equals(vote.getId())).findFirst();
            if (ballot.isEmpty()) {
                issues.add(OrderIssue.warning(OrderSection.VOTES, vote.getVoteType() == VoteType.GAME_LENGTH
                        ? NO_GAME_LENGTH : NO_RULE_BALLOT.formatted(vote.getQuestion())));
            } else if (ballot.get().getBallotValue() < vote.getMinValue() || ballot.get().getBallotValue() > vote.getMaxValue()) {
                issues.add(OrderIssue.error(OrderSection.VOTES,
                        OUT_OF_RANGE.formatted(vote.getQuestion(), vote.getMinValue(), vote.getMaxValue())));
            }
        }
        return issues;
    }
}
