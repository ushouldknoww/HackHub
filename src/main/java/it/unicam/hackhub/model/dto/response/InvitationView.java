package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.Invitation;
import it.unicam.hackhub.model.enums.InvitationStatus;

public record InvitationView(Long id, Long teamId, String teamName, Long inviteeId, InvitationStatus status) {
    public static InvitationView from(Invitation invitation, String teamName) {
        return new InvitationView(invitation.getId(), invitation.getTeam(), teamName, invitation.getInvitee(),
                invitation.getStatus());
    }
}
