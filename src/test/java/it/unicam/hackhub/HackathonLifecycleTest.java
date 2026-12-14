package it.unicam.hackhub;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.model.Hackathon;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.model.valueobjs.Period;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HackathonLifecycleTest {

    private static final LocalDateTime EVENT_START = LocalDateTime.of(2030, 3, 10, 9, 0);
    private static final LocalDateTime EVENT_END = EVENT_START.plusDays(2);

    private static Hackathon newHackathon() {
        return new Hackathon("Lifecycle test", "Software", "Online", true, BigDecimal.ZERO, 4, "Rules",
                1L, 2L, List.of(), "URL", RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION,
                new Period(EVENT_START.minusDays(10), EVENT_START.minusDays(1)),
                new Period(EVENT_START, EVENT_END));
    }

    @Test
    void advancesThroughValidLifecycleStates() {
        Hackathon hackathon = newHackathon();
        assertEquals(HackathonStatus.IN_REGISTRATION, hackathon.getStatus());

        hackathon.closeRegistration();
        assertEquals(HackathonStatus.READY_TO_START, hackathon.getStatus());

        hackathon.start(EVENT_START);
        assertEquals(HackathonStatus.RUNNING, hackathon.getStatus());

        hackathon.startEvaluation(EVENT_END);
        assertEquals(HackathonStatus.IN_EVALUATION, hackathon.getStatus());

        hackathon.close();
        assertEquals(HackathonStatus.CLOSED, hackathon.getStatus());

        hackathon.declareWinner(42L);
        assertEquals(42L, hackathon.getWinnerParticipatingTeamId());
    }

    @Test
    void rejectsSkippingLifecycleStates() {
        Hackathon hackathon = newHackathon();

        assertThrows(DomainException.class, () -> hackathon.start(EVENT_START));
        assertThrows(DomainException.class, () -> hackathon.startEvaluation(EVENT_END));
        assertThrows(DomainException.class, hackathon::close);
        assertThrows(DomainException.class, () -> hackathon.declareWinner(1L));
    }

    @Test
    void cannotStartBeforeTheScheduledStartOrEvaluateBeforeTheEnd() {
        Hackathon hackathon = newHackathon();
        hackathon.closeRegistration();

        assertThrows(DomainException.class, () -> hackathon.start(EVENT_START.minusMinutes(1)));
        hackathon.start(EVENT_START);
        assertThrows(DomainException.class, () -> hackathon.startEvaluation(EVENT_END.minusMinutes(1)));
    }

    @Test
    void winnerCanBeDeclaredOnlyOnce() {
        Hackathon hackathon = newHackathon();
        hackathon.closeRegistration();
        hackathon.start(EVENT_START);
        hackathon.startEvaluation(EVENT_END);
        hackathon.close();

        hackathon.declareWinner(7L);
        assertThrows(DomainException.class, () -> hackathon.declareWinner(8L));
    }

    @Test
    void acceptsRegistrationsOnlyInsideTheWindowWhileOpen() {
        Hackathon hackathon = newHackathon();

        assertFalse(hackathon.acceptsRegistrationsAt(EVENT_START.minusDays(11)));
        assertTrue(hackathon.acceptsRegistrationsAt(EVENT_START.minusDays(5)));
        assertFalse(hackathon.acceptsRegistrationsAt(EVENT_START.minusHours(12)));

        hackathon.closeRegistration();
        assertFalse(hackathon.acceptsRegistrationsAt(EVENT_START.minusDays(5)));
    }
}
