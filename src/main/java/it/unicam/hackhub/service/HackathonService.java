package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.Hackathon;
import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.StaffProfile;
import it.unicam.hackhub.model.Submission;
import it.unicam.hackhub.model.Team;
import it.unicam.hackhub.model.dto.requestdto.CreateHackathonDTO;
import it.unicam.hackhub.model.dto.requestdto.HackathonSearchCriteria;
import it.unicam.hackhub.model.dto.requestdto.PaymentResult;
import it.unicam.hackhub.model.dto.response.LeaderboardEntry;
import it.unicam.hackhub.model.dto.response.PublicHackathonView;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.model.enums.PrizeStatus;
import it.unicam.hackhub.model.valueobjs.Email;
import it.unicam.hackhub.ranking.RankingCandidate;
import it.unicam.hackhub.ranking.RankingService;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.StaffProfileRepository;
import it.unicam.hackhub.repository.SubmissionRepository;
import it.unicam.hackhub.repository.TeamRepository;
import it.unicam.hackhub.utils.IPaymentService;
import it.unicam.hackhub.utils.builders.HackathonBuilder;
import it.unicam.hackhub.validators.HackathonValidator;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class HackathonService {

    private final StaffProfileRepository staffProfileRepository;
    private final HackathonRepository hackathonRepository;
    private final SubmissionRepository submissionRepository;
    private final ParticipatingTeamRepository participatingTeamRepository;
    private final TeamRepository teamRepository;
    private final HackathonValidator hackathonValidator;
    private final RankingService rankingService;
    private final IPaymentService paymentService;
    private final Clock clock;

    public HackathonService(StaffProfileRepository staffProfileRepository,
                            HackathonRepository hackathonRepository,
                            SubmissionRepository submissionRepository,
                            ParticipatingTeamRepository participatingTeamRepository,
                            TeamRepository teamRepository,
                            HackathonValidator hackathonValidator,
                            RankingService rankingService,
                            IPaymentService paymentService,
                            Clock clock) {
        this.staffProfileRepository = staffProfileRepository;
        this.hackathonRepository = hackathonRepository;
        this.submissionRepository = submissionRepository;
        this.participatingTeamRepository = participatingTeamRepository;
        this.teamRepository = teamRepository;
        this.hackathonValidator = hackathonValidator;
        this.rankingService = rankingService;
        this.paymentService = paymentService;
        this.clock = clock;
    }

    @Transactional
    public PublicHackathonView createHackathon(Long organizerId, CreateHackathonDTO dto) {
        hackathonValidator.validate(dto);

        StaffProfile organizer = staffProfileRepository.findById(organizerId)
                .orElseThrow(() -> new NotFoundException("Organizer profile not found"));
        if (hackathonRepository.existsByName(dto.getName().trim())) {
            throw new DomainException("A hackathon with this name already exists");
        }

        Long judgeId = findStaffIdByEmail(dto.getJudgeEmail(), "judge");
        List<Long> mentorIds = new ArrayList<>();
        if (dto.getMentorEmails() != null) {
            for (String mentorEmail : dto.getMentorEmails()) {
                Long mentorId = findStaffIdByEmail(mentorEmail, "mentor");
                if (!mentorIds.contains(mentorId)) {
                    mentorIds.add(mentorId);
                }
            }
        }

        Hackathon hackathon = new HackathonBuilder()
                .buildOrganizer(organizer.getId())
                .buildName(dto.getName().trim())
                .buildType(dto.getType())
                .buildRegulation(dto.getRegulation())
                .buildLocation(dto.getLocation())
                .buildOnline(dto.isOnline())
                .buildPrize(dto.getPrize())
                .buildMaxTeamSize(dto.getMaxTeamSize())
                .buildSubscriptionDates(dto.getSubscriptionDates())
                .buildDates(dto.getDates())
                .buildDelivery(dto.getDelivery())
                .buildJudge(judgeId)
                .buildMentors(mentorIds)
                .buildRankingPolicy(dto.getRankingPolicy())
                .build();

        return PublicHackathonView.from(hackathonRepository.save(hackathon));
    }

    @Transactional
    public void closeRegistration(Long staffProfileId, Long hackathonId) {
        requireOrganizer(hackathonId, staffProfileId);
        hackathonRepository.require(hackathonId).closeRegistration();
    }

    @Transactional
    public void startEvent(Long staffProfileId, Long hackathonId) {
        requireOrganizer(hackathonId, staffProfileId);
        hackathonRepository.require(hackathonId).start(LocalDateTime.now(clock));
    }

    @Transactional
    public void startEvaluation(Long staffProfileId, Long hackathonId) {
        if (!hackathonRepository.existsJudge(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("Only the assigned judge can start the evaluation phase");
        }
        hackathonRepository.require(hackathonId).startEvaluation(LocalDateTime.now(clock));
    }

    /** Ranks the eligible teams with the hackathon's policy and records the first one as winner. */
    @Transactional
    public PublicHackathonView declareWinner(Long staffProfileId, Long hackathonId) {
        requireOrganizer(hackathonId, staffProfileId);
        Hackathon hackathon = hackathonRepository.requireForUpdate(hackathonId);
        if (hackathon.getStatus() != HackathonStatus.CLOSED) {
            throw new DomainException("The hackathon must be closed before a winner is declared");
        }

        List<RankingCandidate> ranking = rankingService.rank(hackathon.getRankingPolicy(), buildCandidates(hackathonId));
        if (ranking.isEmpty()) {
            throw new DomainException("No eligible team with an evaluated submission");
        }
        hackathon.declareWinner(ranking.get(0).participatingTeamId());
        return PublicHackathonView.from(hackathon);
    }

    @Transactional
    public PaymentResult sendPrizeToWinner(Long staffProfileId, Long hackathonId) {
        requireOrganizer(hackathonId, staffProfileId);
        Hackathon hackathon = hackathonRepository.requireForUpdate(hackathonId);
        if (hackathon.getStatus() != HackathonStatus.CLOSED) {
            throw new DomainException("The hackathon is not closed yet");
        }
        Long winnerId = hackathon.getWinnerParticipatingTeamId();
        if (winnerId == null) {
            throw new DomainException("No winner has been declared for this hackathon");
        }
        if (hackathon.getPrizeStatus() == PrizeStatus.PAID) {
            throw new DomainException("The prize has already been paid");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (!hackathon.hasPrize()) {
            hackathon.confirmPrizePaid("NO_PRIZE", now);
            return PaymentResult.ok("NO_PRIZE");
        }

        ParticipatingTeam winner = participatingTeamRepository.findByIdAndHackathonId(winnerId, hackathonId)
                .orElseThrow(() -> new NotFoundException("Winning team not found"));
        PaymentResult result = paymentService.transfer(hackathon.getPrize(), winner.getPayoutAccountRef());
        if (result.isSuccess()) {
            hackathon.confirmPrizePaid(result.getProviderRef(), now);
        } else {
            hackathon.markPrizeFailed(result.getFailureReason(), now);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Page<PublicHackathonView> searchHackathons(HackathonSearchCriteria criteria, Pageable pageable) {
        hackathonValidator.validate(criteria);
        Specification<Hackathon> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (criteria == null) {
                return cb.conjunction();
            }
            if (criteria.nameContains() != null && !criteria.nameContains().isBlank()) {
                String pattern = "%" + criteria.nameContains().trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("name")), pattern));
            }
            if (criteria.status() != null) {
                predicates.add(cb.equal(root.get("status"), criteria.status()));
            }
            if (criteria.isOnline() != null) {
                predicates.add(cb.equal(root.get("online"), criteria.isOnline()));
            }
            if (criteria.startsBefore() != null) {
                predicates.add(cb.lessThan(root.get("dates").<LocalDateTime>get("startAt"),
                        criteria.startsBefore().plusDays(1).atStartOfDay()));
            }
            if (criteria.startsAfter() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dates").<LocalDateTime>get("startAt"),
                        criteria.startsAfter().atStartOfDay()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return hackathonRepository.findAll(specification, pageable).map(PublicHackathonView::from);
    }

    @Transactional(readOnly = true)
    public PublicHackathonView getHackathonDetails(Long hackathonId) {
        return PublicHackathonView.from(hackathonRepository.require(hackathonId));
    }

    @Transactional(readOnly = true)
    public List<LeaderboardEntry> getLeaderboard(Long hackathonId) {
        Hackathon hackathon = hackathonRepository.require(hackathonId);
        if (hackathon.getStatus() != HackathonStatus.CLOSED) {
            throw new DomainException("The final leaderboard is available once evaluations are closed");
        }

        List<RankingCandidate> ranking = rankingService.rank(hackathon.getRankingPolicy(), buildCandidates(hackathonId));
        List<LeaderboardEntry> leaderboard = new ArrayList<>(ranking.size());
        for (int i = 0; i < ranking.size(); i++) {
            leaderboard.add(LeaderboardEntry.from(i + 1, ranking.get(i), hackathon.getWinnerParticipatingTeamId()));
        }
        return List.copyOf(leaderboard);
    }

    /**
     * Eligible teams (not disqualified) that have an evaluated submission. Submissions, evaluations
     * and team names are loaded with one query each instead of one query per team.
     */
    private List<RankingCandidate> buildCandidates(Long hackathonId) {
        List<ParticipatingTeam> eligible = participatingTeamRepository.findEligibleForRanking(hackathonId);
        if (eligible.isEmpty()) {
            return List.of();
        }
        Map<Long, Submission> submissionsByTeam = submissionRepository.findEvaluatedByHackathonId(hackathonId).stream()
                .collect(Collectors.toMap(Submission::getParticipatingTeam, Function.identity()));
        Map<Long, String> teamNames = teamRepository.findAllById(eligible.stream().map(ParticipatingTeam::getTeam).toList())
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName));

        List<RankingCandidate> candidates = new ArrayList<>();
        for (ParticipatingTeam team : eligible) {
            Submission submission = submissionsByTeam.get(team.getId());
            if (submission == null) {
                continue;
            }
            candidates.add(new RankingCandidate(
                    team.getId(),
                    team.getTeam(),
                    teamNames.getOrDefault(team.getTeam(), "Team " + team.getTeam()),
                    submission.getScore(),
                    team.getTotalPenaltyPoints(),
                    submission.getSubmittedAt(),
                    team.getRegisteredAt(),
                    team.getTeamSize()));
        }
        return candidates;
    }

    private Long findStaffIdByEmail(String email, String role) {
        String normalized = new Email(email).getValue();
        return staffProfileRepository.findByEmail(normalized)
                .map(StaffProfile::getId)
                .orElseThrow(() -> new NotFoundException("No staff profile found for the " + role + " email " + normalized));
    }

    private void requireOrganizer(Long hackathonId, Long staffProfileId) {
        if (!hackathonRepository.existsOrganizer(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("Only the organizer of this hackathon can perform this operation");
        }
    }
}
