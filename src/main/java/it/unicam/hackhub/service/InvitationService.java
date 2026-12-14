package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.ForbiddenOperationException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.Invitation;
import it.unicam.hackhub.model.Team;
import it.unicam.hackhub.model.User;
import it.unicam.hackhub.model.dto.response.InvitationView;
import it.unicam.hackhub.model.dto.response.UserSummary;
import it.unicam.hackhub.model.enums.InvitationStatus;
import it.unicam.hackhub.notifications.InvitationCreatedEvent;
import it.unicam.hackhub.repository.InvitationRepository;
import it.unicam.hackhub.repository.TeamRepository;
import it.unicam.hackhub.repository.UserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InvitationService {

    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final InvitationRepository invitationRepository;
    private final ApplicationEventPublisher eventPublisher;

    public InvitationService(UserRepository userRepository, TeamRepository teamRepository,
                             InvitationRepository invitationRepository, ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.teamRepository = teamRepository;
        this.invitationRepository = invitationRepository;
        this.eventPublisher = eventPublisher;
    }

    /** Lets a team leader find the participant to invite. Returns public profile data only. */
    @Transactional(readOnly = true)
    public UserSummary findParticipant(String username) {
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByUsername(normalized)
                .map(UserSummary::from)
                .orElseThrow(() -> new NotFoundException("No participant found with this username"));
    }

    @Transactional
    public InvitationView inviteUser(Long inviterUserId, Long inviteeUserId) {
        Team team = teamRepository.findByLeaderId(inviterUserId)
                .orElseThrow(() -> new ForbiddenOperationException("Only a team leader can invite participants"));
        User invitee = userRepository.findById(inviteeUserId)
                .orElseThrow(() -> new NotFoundException("Invited participant not found"));
        User inviter = userRepository.findById(inviterUserId)
                .orElseThrow(() -> new NotFoundException("Inviting participant not found"));

        if (teamRepository.existsByMemberId(inviteeUserId)) {
            throw new DomainException("The participant is already a member of a team");
        }
        if (invitationRepository.existsByTeamIdAndInviteeIdAndStatus(team.getId(), inviteeUserId, InvitationStatus.PENDING)) {
            throw new DomainException("A pending invitation already exists for this participant");
        }

        Invitation invitation = invitationRepository.save(new Invitation(team.getId(), inviteeUserId));
        eventPublisher.publishEvent(new InvitationCreatedEvent(invitee.getEmail(), invitee.getName(),
                inviter.getName(), team.getName(), invitation.getId()));
        return InvitationView.from(invitation, team.getName());
    }

    @Transactional(readOnly = true)
    public List<InvitationView> getInvitations(Long userId) {
        List<Invitation> invitations = invitationRepository.findByInviteeId(userId);
        Map<Long, String> names = teamRepository
                .findAllById(invitations.stream().map(Invitation::getTeam).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName));
        return invitations.stream()
                .map(invitation -> InvitationView.from(invitation, names.get(invitation.getTeam())))
                .toList();
    }

    @Transactional(readOnly = true)
    public InvitationView getInvitationDetails(Long userId, Long invitationId) {
        Invitation invitation = requireOwnInvitation(userId, invitationId);
        String teamName = teamRepository.findById(invitation.getTeam()).map(Team::getName).orElse(null);
        return InvitationView.from(invitation, teamName);
    }

    @Transactional
    public void acceptInvitation(Long userId, Long invitationId) {
        Invitation invitation = requireOwnInvitation(userId, invitationId);
        if (teamRepository.existsByMemberId(userId)) {
            throw new DomainException("You are already a member of a team");
        }
        Team team = teamRepository.findById(invitation.getTeam())
                .orElseThrow(() -> new NotFoundException("Team not found"));
        invitation.accept();
        team.addMember(userId);
    }

    @Transactional
    public void rejectInvitation(Long userId, Long invitationId) {
        requireOwnInvitation(userId, invitationId).reject();
    }

    private Invitation requireOwnInvitation(Long userId, Long invitationId) {
        return invitationRepository.findByIdAndInviteeId(invitationId, userId)
                .orElseThrow(() -> new NotFoundException("Invitation not found"));
    }
}
