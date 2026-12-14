package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.Submission;
import it.unicam.hackhub.model.dto.requestdto.AddEvaluationDTO;
import it.unicam.hackhub.model.dto.response.SubmissionView;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.SubmissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvaluationService {

    private final HackathonRepository hackathonRepository;
    private final SubmissionRepository submissionRepository;
    private final TeamNameResolver teamNames;

    public EvaluationService(HackathonRepository hackathonRepository, SubmissionRepository submissionRepository,
                             TeamNameResolver teamNames) {
        this.hackathonRepository = hackathonRepository;
        this.submissionRepository = submissionRepository;
        this.teamNames = teamNames;
    }

    @Transactional
    public SubmissionView addEvaluation(Long staffProfileId, Long hackathonId, Long submissionId, AddEvaluationDTO dto) {
        requireJudgeDuringEvaluation(staffProfileId, hackathonId);
        Submission submission = submissionRepository.findByIdAndHackathonId(submissionId, hackathonId)
                .orElseThrow(() -> new NotFoundException("Submission not found for this hackathon"));
        submission.addEvaluation(dto.getScore(), dto.getComment().trim());
        return SubmissionView.from(submissionRepository.save(submission),
                teamNames.byParticipatingTeamId(submission.getParticipatingTeam()));
    }

    /** Closes the evaluation phase once every submission has been evaluated. */
    @Transactional
    public void confirmEvaluations(Long staffProfileId, Long hackathonId) {
        requireJudgeDuringEvaluation(staffProfileId, hackathonId);
        if (submissionRepository.existsByHackathonIdAndEvaluationIsNull(hackathonId)) {
            throw new DomainException("Some submissions have not been evaluated yet");
        }
        hackathonRepository.require(hackathonId).close();
    }

    private void requireJudgeDuringEvaluation(Long staffProfileId, Long hackathonId) {
        if (!hackathonRepository.existsJudge(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("Only the judge assigned to this hackathon can evaluate submissions");
        }
        if (hackathonRepository.requireStatus(hackathonId) != HackathonStatus.IN_EVALUATION) {
            throw new DomainException("The hackathon is not in its evaluation phase");
        }
    }
}
