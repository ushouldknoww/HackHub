package it.unicam.hackhub.controller;

import it.unicam.hackhub.model.dto.requestdto.AddEvaluationDTO;
import it.unicam.hackhub.model.dto.response.SubmissionView;
import it.unicam.hackhub.security.ActorPrincipal;
import it.unicam.hackhub.service.EvaluationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/hackathons/{hackathonId}/submissions/{submissionId}/evaluations")
public class EvaluationController {

    private final EvaluationService evaluationService;

    public EvaluationController(EvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<SubmissionView> add(@AuthenticationPrincipal ActorPrincipal actor,
                                              @PathVariable Long hackathonId, @PathVariable Long submissionId,
                                              @Valid @RequestBody AddEvaluationDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(evaluationService.addEvaluation(actor.getSubjectId(), hackathonId, submissionId, dto));
    }
}
