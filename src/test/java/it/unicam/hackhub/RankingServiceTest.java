package it.unicam.hackhub;

import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.ranking.RankingCandidate;
import it.unicam.hackhub.ranking.RankingService;
import it.unicam.hackhub.ranking.ScoreThenEarliestSubmissionStrategy;
import it.unicam.hackhub.ranking.ScoreThenRegistrationOrderStrategy;
import it.unicam.hackhub.ranking.ScoreThenSmallerTeamThenEarliestSubmissionStrategy;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RankingServiceTest {

    private static final LocalDateTime T = LocalDateTime.of(2030, 5, 1, 12, 0);

    private final RankingService rankingService = new RankingService(List.of(
            new ScoreThenEarliestSubmissionStrategy(),
            new ScoreThenRegistrationOrderStrategy(),
            new ScoreThenSmallerTeamThenEarliestSubmissionStrategy()));

    private static RankingCandidate candidate(long id, int score, int penalty, int submittedAfterMinutes,
                                              int registeredAfterMinutes, int teamSize) {
        return new RankingCandidate(id, id * 10, "Team " + id, score, penalty,
                T.plusMinutes(submittedAfterMinutes), T.minusDays(5).plusMinutes(registeredAfterMinutes), teamSize);
    }

    private static List<Long> ids(List<RankingCandidate> ranking) {
        return ranking.stream().map(RankingCandidate::participatingTeamId).toList();
    }

    @Test
    void ordersByFinalScoreAfterPenalties() {
        List<RankingCandidate> ranking = rankingService.rank(RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION, List.of(
                candidate(1, 9, 3, 0, 0, 3),   // final 6
                candidate(2, 7, 0, 0, 0, 3),   // final 7
                candidate(3, 8, 0, 0, 0, 3))); // final 8

        assertEquals(List.of(3L, 2L, 1L), ids(ranking));
    }

    @Test
    void earliestSubmissionBreaksTies() {
        List<RankingCandidate> ranking = rankingService.rank(RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION, List.of(
                candidate(1, 8, 0, 30, 0, 2),
                candidate(2, 8, 0, 10, 5, 4)));

        assertEquals(List.of(2L, 1L), ids(ranking));
    }

    @Test
    void registrationOrderBreaksTies() {
        List<RankingCandidate> ranking = rankingService.rank(RankingPolicy.SCORE_DESC_THEN_TEAM_REGISTRATION_ORDER, List.of(
                candidate(1, 8, 0, 10, 60, 2),
                candidate(2, 8, 0, 30, 5, 4)));

        assertEquals(List.of(2L, 1L), ids(ranking));
    }

    @Test
    void smallerTeamThenEarliestSubmissionBreaksTies() {
        List<RankingCandidate> ranking = rankingService.rank(
                RankingPolicy.SCORE_DESC_THEN_MINOR_TEAM_SIZE_THEN_EARLIEST_SUBMISSION, List.of(
                        candidate(1, 8, 0, 10, 0, 4),
                        candidate(2, 8, 0, 30, 0, 2),
                        candidate(3, 8, 0, 20, 0, 2)));

        assertEquals(List.of(3L, 2L, 1L), ids(ranking));
    }

    @Test
    void fullTiesAreResolvedDeterministicallyByParticipatingTeamId() {
        List<RankingCandidate> ranking = rankingService.rank(RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION, List.of(
                candidate(9, 8, 0, 10, 0, 3),
                candidate(4, 8, 0, 10, 0, 3)));

        assertEquals(List.of(4L, 9L), ids(ranking));
    }

    @Test
    void everyPolicyMustHaveAStrategy() {
        assertThrows(IllegalStateException.class,
                () -> new RankingService(List.of(new ScoreThenEarliestSubmissionStrategy())));
    }
}
