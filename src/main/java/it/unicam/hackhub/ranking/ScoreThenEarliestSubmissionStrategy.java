package it.unicam.hackhub.ranking;

import it.unicam.hackhub.model.enums.RankingPolicy;
import org.springframework.stereotype.Component;

import java.util.Comparator;

/** Ties on final score are broken in favour of the team that submitted first. */
@Component
public class ScoreThenEarliestSubmissionStrategy implements RankingStrategy {

    @Override
    public RankingPolicy policy() {
        return RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION;
    }

    @Override
    public Comparator<RankingCandidate> comparator() {
        return BY_FINAL_SCORE_DESC.thenComparing(RankingCandidate::submittedAt);
    }
}
