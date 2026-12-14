package it.unicam.hackhub.validators;

import it.unicam.hackhub.model.dto.requestdto.CreateHackathonDTO;
import it.unicam.hackhub.model.dto.requestdto.HackathonSearchCriteria;
import it.unicam.hackhub.model.valueobjs.Period;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Cross-field rules that Bean Validation annotations on the DTOs cannot express on their own
 * (date windows that depend on each other and on the current time).
 */
@Component
public class HackathonValidator {

    private final Clock clock;

    public HackathonValidator(Clock clock) {
        this.clock = clock;
    }

    public void validate(CreateHackathonDTO dto) {
        if (dto == null) {
            throw new IllegalArgumentException("Hackathon data is required");
        }
        if (dto.getPrize() == null || dto.getPrize().signum() < 0) {
            throw new IllegalArgumentException("The prize must not be negative");
        }
        if (dto.getMaxTeamSize() <= 0) {
            throw new IllegalArgumentException("The maximum team size must be greater than zero");
        }
        validateDates(dto.getSubscriptionDates(), dto.getDates());
    }

    public void validate(HackathonSearchCriteria criteria) {
        if (criteria != null && criteria.startsAfter() != null && criteria.startsBefore() != null
                && criteria.startsAfter().isAfter(criteria.startsBefore())) {
            throw new IllegalArgumentException("'startsAfter' must not be later than 'startsBefore'");
        }
    }

    private void validateDates(Period registration, Period event) {
        if (registration == null || registration.getStartAt() == null || registration.getEndAt() == null) {
            throw new IllegalArgumentException("Registration start and end dates are required");
        }
        if (event == null || event.getStartAt() == null || event.getEndAt() == null) {
            throw new IllegalArgumentException("Event start and end dates are required");
        }
        if (registration.getStartAt().isAfter(registration.getEndAt())) {
            throw new IllegalArgumentException("Registration must open before it closes");
        }
        if (event.getStartAt().isAfter(event.getEndAt())) {
            throw new IllegalArgumentException("The event must start before it ends");
        }
        if (registration.getEndAt().isBefore(LocalDateTime.now(clock))) {
            throw new IllegalArgumentException("Registration must not close in the past");
        }
        if (event.getStartAt().isBefore(registration.getStartAt())) {
            throw new IllegalArgumentException("The event cannot start before registration opens");
        }
        if (registration.getEndAt().isAfter(event.getEndAt())) {
            throw new IllegalArgumentException("Registration cannot close after the event ends");
        }
    }
}
