package it.unicam.hackhub.model;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.model.enums.InvitationStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "invitations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Invitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_id", nullable = false)
    private Long team;

    @Column(name = "invitee_id", nullable = false)
    private Long invitee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvitationStatus status;

    public Invitation(Long teamId, Long inviteeId) {
        this.team = teamId;
        this.invitee = inviteeId;
        this.status = InvitationStatus.PENDING;
    }

    public void accept() {
        requirePending();
        this.status = InvitationStatus.ACCEPTED;
    }

    public void reject() {
        requirePending();
        this.status = InvitationStatus.REJECTED;
    }

    private void requirePending() {
        if (this.status != InvitationStatus.PENDING) {
            throw new DomainException("The invitation is no longer pending");
        }
    }
}