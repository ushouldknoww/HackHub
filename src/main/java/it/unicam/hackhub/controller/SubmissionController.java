package it.unicam.hackhub.controller;

import it.unicam.hackhub.model.dto.requestdto.AddSubmissionDTO;
import it.unicam.hackhub.model.dto.response.SubmissionView;
import it.unicam.hackhub.security.ActorPrincipal;
import it.unicam.hackhub.service.SubmissionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hackathons/{hackathonId}/submissions")
public class SubmissionController {

    private final SubmissionService submissionService;

    public SubmissionController(SubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping
    @PreAuthorize("hasRole('PARTICIPANT')")
    public ResponseEntity<SubmissionView> create(@AuthenticationPrincipal ActorPrincipal actor,
                                                 @PathVariable Long hackathonId, @Valid @RequestBody AddSubmissionDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(submissionService.createSubmission(actor.getSubjectId(), hackathonId, dto));
    }

    @GetMapping
    @PreAuthorize("hasRole('STAFF')")
    public List<SubmissionView> list(@AuthenticationPrincipal ActorPrincipal actor, @PathVariable Long hackathonId) {
        return submissionService.getSubmissions(actor.getSubjectId(), hackathonId);
    }

    @GetMapping("/{submissionId}")
    @PreAuthorize("hasRole('STAFF')")
    public SubmissionView getDetails(@AuthenticationPrincipal ActorPrincipal actor,
                                     @PathVariable Long hackathonId, @PathVariable Long submissionId) {
        return submissionService.getSubmissionDetails(actor.getSubjectId(), hackathonId, submissionId);
    }
}
