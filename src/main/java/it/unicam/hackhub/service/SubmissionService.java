package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.Submission;
import it.unicam.hackhub.model.dto.requestdto.AddSubmissionDTO;
import it.unicam.hackhub.model.dto.response.SubmissionView;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.SubmissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class SubmissionService {

    private final SubmissionRepository submissionRepository;
    private final HackathonRepository hackathonRepository;
    private final ParticipatingTeamRepository participatingTeamRepository;
    private final TeamNameResolver teamNames;
    private final Clock clock;

    public SubmissionService(SubmissionRepository submissionRepository,
                             HackathonRepository hackathonRepository,
                             ParticipatingTeamRepository participatingTeamRepository,
                             TeamNameResolver teamNames,
                             Clock clock) {
        this.submissionRepository = submissionRepository;
        this.hackathonRepository = hackathonRepository;
        this.participatingTeamRepository = participatingTeamRepository;
        this.teamNames = teamNames;
        this.clock = clock;
    }

    @Transactional
    public SubmissionView createSubmission(Long userId, Long hackathonId, AddSubmissionDTO dto) {
        if (hackathonRepository.requireStatus(hackathonId) != HackathonStatus.RUNNING) {
            throw new DomainException("Submissions are accepted only while the hackathon is running");
        }
        ParticipatingTeam participatingTeam = participatingTeamRepository
                .findByHackathonIdAndActiveMemberId(hackathonId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("You are not an active member of a team registered for this hackathon"));
        if (participatingTeam.isDisqualified()) {
            throw new DomainException("The team has been disqualified");
        }
        if (submissionRepository.existsByParticipatingTeamId(participatingTeam.getId())) {
            throw new DomainException("The team has already submitted a project");
        }

        Submission submission = new Submission(hackathonId, participatingTeam.getId(), dto.getResponse(),
                dto.getResponseURL(), LocalDateTime.now(clock));
        return SubmissionView.from(submissionRepository.save(submission), teamNames.byParticipatingTeamId(participatingTeam.getId()));
    }

    @Transactional(readOnly = true)
    public List<SubmissionView> getSubmissions(Long staffProfileId, Long hackathonId) {
        requireStaff(hackathonId, staffProfileId);
        List<Submission> submissions = submissionRepository.findByHackathonId(hackathonId);
        Map<Long, String> names = teamNames.byParticipatingTeamId(
                submissions.stream().map(Submission::getParticipatingTeam).toList());
        return submissions.stream()
                .map(submission -> SubmissionView.from(submission, names.get(submission.getParticipatingTeam())))
                .toList();
    }

    @Transactional(readOnly = true)
    public SubmissionView getSubmissionDetails(Long staffProfileId, Long hackathonId, Long submissionId) {
        requireStaff(hackathonId, staffProfileId);
        return submissionRepository.findByIdAndHackathonId(submissionId, hackathonId)
                .map(submission -> SubmissionView.from(submission, teamNames.byParticipatingTeamId(submission.getParticipatingTeam())))
                .orElseThrow(() -> new NotFoundException("Submission not found for this hackathon"));
    }

    private void requireStaff(Long hackathonId, Long staffProfileId) {
        if (!hackathonRepository.existsStaff(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("You are not part of this hackathon's staff");
        }
    }
}
