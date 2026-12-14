package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.SupportRequest;
import it.unicam.hackhub.model.dto.CallBookingRequest;
import it.unicam.hackhub.model.dto.requestdto.BookSupportCallDTO;
import it.unicam.hackhub.model.dto.requestdto.CallBookingResult;
import it.unicam.hackhub.model.dto.requestdto.CreateSupportRequestDTO;
import it.unicam.hackhub.model.dto.requestdto.ReplySupportRequestDTO;
import it.unicam.hackhub.model.dto.response.SupportRequestView;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.repository.HackathonRepository;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.SupportRequestRepository;
import it.unicam.hackhub.utils.facade.ICalendarService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Support tickets opened by participants and handled by the hackathon's mentors. */
@Service
public class SupportRequestService {

    private static final Duration MAX_CALL_DURATION = Duration.ofHours(4);

    private final ParticipatingTeamRepository participatingTeamRepository;
    private final SupportRequestRepository supportRequestRepository;
    private final HackathonRepository hackathonRepository;
    private final ICalendarService calendarService;
    private final TeamNameResolver teamNames;
    private final Clock clock;

    public SupportRequestService(ParticipatingTeamRepository participatingTeamRepository,
                                 SupportRequestRepository supportRequestRepository,
                                 HackathonRepository hackathonRepository,
                                 ICalendarService calendarService,
                                 TeamNameResolver teamNames,
                                 Clock clock) {
        this.participatingTeamRepository = participatingTeamRepository;
        this.supportRequestRepository = supportRequestRepository;
        this.hackathonRepository = hackathonRepository;
        this.calendarService = calendarService;
        this.teamNames = teamNames;
        this.clock = clock;
    }

    @Transactional
    public SupportRequestView createSupportRequest(Long userId, Long hackathonId, CreateSupportRequestDTO dto) {
        requireRunning(hackathonId);
        ParticipatingTeam team = participatingTeamRepository.findByHackathonIdAndActiveMemberId(hackathonId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("You are not an active member of a team registered for this hackathon"));

        SupportRequest request = new SupportRequest(hackathonId, team.getId(), dto.getTitle().trim(),
                dto.getDescription().trim(), dto.getUrgency(), LocalDateTime.now(clock));
        return view(supportRequestRepository.save(request));
    }

    @Transactional(readOnly = true)
    public List<SupportRequestView> getSupportRequests(Long staffProfileId, Long hackathonId) {
        requireMentor(hackathonId, staffProfileId);
        List<SupportRequest> requests = supportRequestRepository.findByHackathonId(hackathonId);
        Map<Long, String> names = teamNames.byParticipatingTeamId(
                requests.stream().map(SupportRequest::getParticipatingTeam).distinct().toList());
        return requests.stream()
                .map(request -> SupportRequestView.from(request, names.get(request.getParticipatingTeam())))
                .toList();
    }

    @Transactional(readOnly = true)
    public SupportRequestView getSupportRequestDetails(Long staffProfileId, Long hackathonId, Long supportRequestId) {
        requireMentor(hackathonId, staffProfileId);
        return view(requireRequest(supportRequestId, hackathonId));
    }

    @Transactional
    public SupportRequestView replyToSupportRequest(Long staffProfileId, Long hackathonId, Long supportRequestId,
                                                    ReplySupportRequestDTO dto) {
        SupportRequest request = requireOpenRequestForMentor(staffProfileId, hackathonId, supportRequestId);
        request.addReply(staffProfileId, dto.getMessage().trim(), LocalDateTime.now(clock));
        return view(request);
    }

    @Transactional
    public SupportRequestView bookSupportCall(Long staffProfileId, Long hackathonId, Long supportRequestId,
                                              BookSupportCallDTO dto) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (dto.getDuration().isNegative() || dto.getDuration().isZero() || dto.getDuration().compareTo(MAX_CALL_DURATION) > 0) {
            throw new IllegalArgumentException("The call duration must be positive and at most " + MAX_CALL_DURATION.toHours() + " hours");
        }
        if (!dto.getStartsAt().isAfter(now)) {
            throw new IllegalArgumentException("The call must be scheduled in the future");
        }

        SupportRequest request = requireOpenRequestForMentor(staffProfileId, hackathonId, supportRequestId);
        ParticipatingTeam team = participatingTeamRepository.findByIdAndHackathonId(request.getParticipatingTeam(), hackathonId)
                .orElseThrow(() -> new NotFoundException("Participating team not found for this hackathon"));

        CallBookingResult booking = calendarService.scheduleCall(new CallBookingRequest(
                staffProfileId, dto.getTitle().trim(), dto.getDescription().trim(), dto.getStartsAt(),
                dto.getDuration(), team.getContactEmail()));
        if (!booking.isSuccess()) {
            throw new DomainException("The call could not be scheduled: " + booking.getFailureReason());
        }

        request.scheduleCall(staffProfileId, dto.getStartsAt(), dto.getDuration(), booking.getEventId(),
                booking.getMeetingURL(), now);
        return view(request);
    }

    private SupportRequestView view(SupportRequest request) {
        return SupportRequestView.from(request, teamNames.byParticipatingTeamId(request.getParticipatingTeam()));
    }

    private SupportRequest requireOpenRequestForMentor(Long staffProfileId, Long hackathonId, Long supportRequestId) {
        requireMentor(hackathonId, staffProfileId);
        requireRunning(hackathonId);
        SupportRequest request = requireRequest(supportRequestId, hackathonId);
        if (!request.isOpen()) {
            throw new DomainException("The support request has already been handled");
        }
        return request;
    }

    private SupportRequest requireRequest(Long supportRequestId, Long hackathonId) {
        return supportRequestRepository.findByIdAndHackathonId(supportRequestId, hackathonId)
                .orElseThrow(() -> new NotFoundException("Support request not found for this hackathon"));
    }

    private void requireRunning(Long hackathonId) {
        if (hackathonRepository.requireStatus(hackathonId) != HackathonStatus.RUNNING) {
            throw new DomainException("Support is available only while the hackathon is running");
        }
    }

    private void requireMentor(Long hackathonId, Long staffProfileId) {
        if (!hackathonRepository.existsMentor(hackathonId, staffProfileId)) {
            throw new ForbiddenOperationException("Only a mentor of this hackathon can handle support requests");
        }
    }
}
