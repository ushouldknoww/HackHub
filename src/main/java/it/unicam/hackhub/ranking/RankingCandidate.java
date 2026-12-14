package it.unicam.hackhub.ranking;

import java.time.LocalDateTime;

/**
 * Snapshot of an eligible team at ranking time: everything a {@link RankingStrategy} needs to order
 * teams, plus the data shown on the public leaderboard.
 */
public record RankingCandidate(
        Long participatingTeamId,
        Long teamId,
        String teamName,
        int submissionScore,
        int penaltyPoints,
        LocalDateTime submittedAt,
        LocalDateTime teamRegisteredAt,
        int teamSize
) {
    /** Judge score minus the penalty points assigned by the organizer. */
    public int finalScore() {
        return submissionScore - penaltyPoints;
    }
}
