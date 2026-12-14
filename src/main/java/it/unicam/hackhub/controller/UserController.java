package it.unicam.hackhub.controller;

import it.unicam.hackhub.auth.ActorProfile;
import it.unicam.hackhub.auth.AuthService;
import it.unicam.hackhub.model.dto.response.UserSummary;
import it.unicam.hackhub.security.ActorPrincipal;
import it.unicam.hackhub.service.InvitationService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final AuthService authService;
    private final InvitationService invitationService;

    public UserController(AuthService authService, InvitationService invitationService) {
        this.authService = authService;
        this.invitationService = invitationService;
    }

    @GetMapping("/me")
    public ActorProfile me(@AuthenticationPrincipal ActorPrincipal principal) {
        return authService.profile(principal);
    }

    /** Finds a participant by exact username, so a team leader can obtain the id to invite. */
    @GetMapping("/search")
    @PreAuthorize("hasRole('PARTICIPANT')")
    public UserSummary findByUsername(@RequestParam String username) {
        return invitationService.findParticipant(username);
    }
}
