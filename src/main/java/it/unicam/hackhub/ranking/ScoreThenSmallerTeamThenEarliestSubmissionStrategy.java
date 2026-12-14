package it.unicam.hackhub.ranking;

import it.unicam.hackhub.model.enums.RankingPolicy;
import org.springframework.stereotype.Component;

import java.util.Comparator;

/** Ties on final score favour the smaller team; remaining ties favour the earliest submission. */
@Component
public class ScoreThenSmallerTeamThenEarliestSubmissionStrategy implements RankingStrategy {

    @Override
    public RankingPolicy policy() {
        return RankingPolicy.SCORE_DESC_THEN_MINOR_TEAM_SIZE_THEN_EARLIEST_SUBMISSION;
    }

    @Override
    public Comparator<RankingCandidate> comparator() {
        return BY_FINAL_SCORE_DESC
                .thenComparingInt(RankingCandidate::teamSize)
                .thenComparing(RankingCandidate::submittedAt);
    }
}
