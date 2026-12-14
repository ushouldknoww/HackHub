package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.Hackathon;
import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.Team;
import it.unicam.hackhub.model.dto.requestdto.RegisterTeamDTO;
import it.unicam.hackhub.model.dto.response.ParticipatingTeamView;
import it.unicam.hackhub.model.valueobjs.Email;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.SubmissionRepository;
import it.unicam.hackhub.repository.TeamRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class ParticipatingTeamService {

    private final TeamRepository teamRepository;
    private final HackathonRepository hackathonRepository;
    private final ParticipatingTeamRepository participatingTeamRepository;
    private final SubmissionRepository submissionRepository;
    private final Clock clock;

    public ParticipatingTeamService(TeamRepository teamRepository,
                                    HackathonRepository hackathonRepository,
                                    ParticipatingTeamRepository participatingTeamRepository,
                                    SubmissionRepository submissionRepository,
                                    Clock clock) {
        this.teamRepository = teamRepository;
        this.hackathonRepository = hackathonRepository;
        this.participatingTeamRepository = participatingTeamRepository;
        this.submissionRepository = submissionRepository;
        this.clock = clock;
    }

    /** Registers the caller's team; the current members are snapshotted as the team's active members. */
    @Transactional
    public ParticipatingTeamView registerTeamToHackathon(Long userId, Long hackathonId, RegisterTeamDTO dto) {
        Team team = teamRepository.findByLeaderId(userId)
                .orElseThrow(() -> new ForbiddenOperationException("Only a team leader can register the team"));
        Hackathon hackathon = hackathonRepository.require(hackathonId);

        LocalDateTime now = LocalDateTime.now(clock);
        if (!hackathon.acceptsRegistrationsAt(now)) {
            throw new DomainException("Registration for this hackathon is not open");
        }
        if (participatingTeamRepository.existsByHackathonIdAndTeamId(hackathonId, team.getId())) {
            throw new DomainException("The team is already registered for this hackathon");
        }
        if (team.getTeamSize() > hackathon.getMaxTeamSize()) {
            throw new DomainException("The team has more members than this hackathon allows ("
                    + hackathon.getMaxTeamSize() + ")");
        }

        ParticipatingTeam participatingTeam = new ParticipatingTeam(
                hackathonId,
                team.getId(),
                team.getMemberIdsSnapshot(),
                new Email(dto.getContactEmail()).getValue(),
                dto.getPayoutMethod(),
                dto.getPayoutRef().trim(),
                now
        );
        return ParticipatingTeamView.from(participatingTeamRepository.save(participatingTeam), false);
    }

    /** The caller's registration to this hackathon, if one of their teams is taking part. */
    @Transactional(readOnly = true)
    public ParticipatingTeamView getMyParticipation(Long userId, Long hackathonId) {
        ParticipatingTeam participatingTeam = participatingTeamRepository
                .findByHackathonIdAndActiveMemberId(hackathonId, userId)
                .orElseThrow(() -> new NotFoundException("You are not taking part in this hackathon"));
        return ParticipatingTeamView.from(participatingTeam,
                submissionRepository.existsByParticipatingTeamId(participatingTeam.getId()));
    }
}
