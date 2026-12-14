package it.unicam.hackhub.controller;

import it.unicam.hackhub.model.dto.requestdto.BookSupportCallDTO;
import it.unicam.hackhub.model.dto.requestdto.CreateSupportRequestDTO;
import it.unicam.hackhub.model.dto.requestdto.ReplySupportRequestDTO;
import it.unicam.hackhub.model.dto.response.SupportRequestView;
import it.unicam.hackhub.security.ActorPrincipal;
import it.unicam.hackhub.service.SupportRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hackathons/{hackathonId}/support-requests")
public class SupportRequestController {

    private final SupportRequestService supportRequestService;

    public SupportRequestController(SupportRequestService supportRequestService) {
        this.supportRequestService = supportRequestService;
    }

    @PostMapping
    @PreAuthorize("hasRole('PARTICIPANT')")
    public ResponseEntity<SupportRequestView> create(@AuthenticationPrincipal ActorPrincipal actor,
                                                     @PathVariable Long hackathonId,
                                                     @Valid @RequestBody CreateSupportRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supportRequestService.createSupportRequest(actor.getSubjectId(), hackathonId, dto));
    }

    @GetMapping
    @PreAuthorize("hasRole('STAFF')")
    public List<SupportRequestView> list(@AuthenticationPrincipal ActorPrincipal actor, @PathVariable Long hackathonId) {
        return supportRequestService.getSupportRequests(actor.getSubjectId(), hackathonId);
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("hasRole('STAFF')")
    public SupportRequestView getDetails(@AuthenticationPrincipal ActorPrincipal actor,
                                         @PathVariable Long hackathonId, @PathVariable Long requestId) {
        return supportRequestService.getSupportRequestDetails(actor.getSubjectId(), hackathonId, requestId);
    }

    @PostMapping("/{requestId}/reply")
    @PreAuthorize("hasRole('STAFF')")
    public SupportRequestView reply(@AuthenticationPrincipal ActorPrincipal actor,
                                    @PathVariable Long hackathonId, @PathVariable Long requestId,
                                    @Valid @RequestBody ReplySupportRequestDTO dto) {
        return supportRequestService.replyToSupportRequest(actor.getSubjectId(), hackathonId, requestId, dto);
    }

    @PostMapping("/{requestId}/calls")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<SupportRequestView> bookCall(@AuthenticationPrincipal ActorPrincipal actor,
                                                       @PathVariable Long hackathonId, @PathVariable Long requestId,
                                                       @Valid @RequestBody BookSupportCallDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(supportRequestService.bookSupportCall(actor.getSubjectId(), hackathonId, requestId, dto));
    }
}
