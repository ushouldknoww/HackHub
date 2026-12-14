package it.unicam.hackhub.controller;

import it.unicam.hackhub.model.dto.response.InvitationView;
import it.unicam.hackhub.security.ActorPrincipal;
import it.unicam.hackhub.service.InvitationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/invitations")
@PreAuthorize("hasRole('PARTICIPANT')")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @GetMapping
    public List<InvitationView> list(@AuthenticationPrincipal ActorPrincipal actor) {
        return invitationService.getInvitations(actor.getSubjectId());
    }

    @GetMapping("/{invitationId}")
    public InvitationView details(@AuthenticationPrincipal ActorPrincipal actor, @PathVariable Long invitationId) {
        return invitationService.getInvitationDetails(actor.getSubjectId(), invitationId);
    }

    @PostMapping("/invite/{inviteeId}")
    public ResponseEntity<InvitationView> invite(@AuthenticationPrincipal ActorPrincipal actor, @PathVariable Long inviteeId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(invitationService.inviteUser(actor.getSubjectId(), inviteeId));
    }

    @PostMapping("/{invitationId}/accept")
    public ResponseEntity<Void> accept(@AuthenticationPrincipal ActorPrincipal actor, @PathVariable Long invitationId) {
        invitationService.acceptInvitation(actor.getSubjectId(), invitationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{invitationId}/reject")
    public ResponseEntity<Void> reject(@AuthenticationPrincipal ActorPrincipal actor, @PathVariable Long invitationId) {
        invitationService.rejectInvitation(actor.getSubjectId(), invitationId);
        return ResponseEntity.noContent().build();
    }
}
