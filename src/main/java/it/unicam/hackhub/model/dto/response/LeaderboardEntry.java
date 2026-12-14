package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.ranking.RankingCandidate;

import java.time.LocalDateTime;

public record LeaderboardEntry(
        int rank,
        Long participatingTeamId,
        Long teamId,
        String teamName,
        int submissionScore,
        int penaltyPoints,
        int finalScore,
        LocalDateTime submittedAt,
        LocalDateTime teamRegisteredAt,
        boolean winner
) {
    public static LeaderboardEntry from(int rank, RankingCandidate candidate, Long winnerParticipatingTeamId) {
        return new LeaderboardEntry(rank, candidate.participatingTeamId(), candidate.teamId(), candidate.teamName(),
                candidate.submissionScore(), candidate.penaltyPoints(), candidate.finalScore(),
                candidate.submittedAt(), candidate.teamRegisteredAt(),
                candidate.participatingTeamId().equals(winnerParticipatingTeamId));
    }
}
