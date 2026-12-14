package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.Evaluation;
import it.unicam.hackhub.model.Submission;

import java.time.LocalDateTime;

/** A team submission; {@code score} and {@code evaluationComment} are null until the judge evaluates it. */
public record SubmissionView(
        Long id,
        Long hackathonId,
        Long participatingTeamId,
        String teamName,
        String response,
        String responseURL,
        LocalDateTime submittedAt,
        Integer score,
        String evaluationComment
) {
    public static SubmissionView from(Submission submission, String teamName) {
        Evaluation evaluation = submission.getEvaluation();
        return new SubmissionView(submission.getId(), submission.getHackathon(), submission.getParticipatingTeam(),
                teamName, submission.getResponse(), submission.getResponseURL(), submission.getSubmittedAt(),
                evaluation != null ? evaluation.getScore() : null,
                evaluation != null ? evaluation.getComment() : null);
    }
}
