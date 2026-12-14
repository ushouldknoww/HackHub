package it.unicam.hackhub.ranking;

import it.unicam.hackhub.model.enums.RankingPolicy;

import java.util.Comparator;

/**
 * Strategy pattern: each implementation encodes the ordering rule of one {@link RankingPolicy}.
 * The comparator sorts the best team first.
 */
public interface RankingStrategy {

    /** Highest final score first; shared by every policy before its own tie-breakers. */
    Comparator<RankingCandidate> BY_FINAL_SCORE_DESC =
            Comparator.comparingInt(RankingCandidate::finalScore).reversed();

    RankingPolicy policy();

    Comparator<RankingCandidate> comparator();
}
