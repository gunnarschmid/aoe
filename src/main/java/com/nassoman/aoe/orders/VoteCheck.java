package com.nassoman.aoe.orders;

import com.nassoman.aoe.i18n.Texts;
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

    static final String NO_GAME_LENGTH = "orders.vote.noGameLength";
    static final String NO_RULE_BALLOT = "orders.vote.noRuleBallot";
    static final String OUT_OF_RANGE = "orders.vote.outOfRange";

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
                        ? Texts.t(NO_GAME_LENGTH) : Texts.t(NO_RULE_BALLOT, VoteRequests.question(vote))));
            } else if (ballot.get().getBallotValue() < vote.getMinValue() || ballot.get().getBallotValue() > vote.getMaxValue()) {
                issues.add(OrderIssue.error(OrderSection.VOTES,
                        Texts.t(OUT_OF_RANGE, VoteRequests.question(vote), vote.getMinValue(), vote.getMaxValue())));
            }
        }
        return issues;
    }
}
