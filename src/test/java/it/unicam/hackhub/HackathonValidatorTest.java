package it.unicam.hackhub;

import it.unicam.hackhub.model.dto.requestdto.CreateHackathonDTO;
import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.model.valueobjs.Period;
import it.unicam.hackhub.validators.HackathonValidator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HackathonValidatorTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Rome");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-10T09:00:00Z"), ZONE);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private final HackathonValidator validator = new HackathonValidator(CLOCK);

    private static CreateHackathonDTO dto(BigDecimal prize, Period registration, Period event) {
        return new CreateHackathonDTO("Campus Hack", "Software", "Rules", true, null, "Online", prize, 4,
                registration, event, "judge@example.com", List.of(), RankingPolicy.SCORE_DESC_THEN_EARLIEST_SUBMISSION);
    }

    @Test
    void acceptsAConsistentSchedule() {
        assertDoesNotThrow(() -> validator.validate(dto(new BigDecimal("100.00"),
                new Period(NOW, NOW.plusDays(1)), new Period(NOW.plusDays(2), NOW.plusDays(3)))));
    }

    @Test
    void rejectsNegativePrize() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(dto(new BigDecimal("-1"),
                new Period(NOW, NOW.plusDays(1)), new Period(NOW.plusDays(2), NOW.plusDays(3)))));
    }

    @Test
    void rejectsInvertedRegistrationWindow() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(dto(BigDecimal.TEN,
                new Period(NOW.plusDays(2), NOW.plusDays(1)), new Period(NOW.plusDays(3), NOW.plusDays(4)))));
    }

    @Test
    void rejectsRegistrationThatAlreadyClosed() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(dto(BigDecimal.TEN,
                new Period(NOW.minusDays(3), NOW.minusDays(1)), new Period(NOW.minusDays(1), NOW.plusDays(1)))));
    }

    @Test
    void rejectsEventStartingBeforeRegistrationOpens() {
        assertThrows(IllegalArgumentException.class, () -> validator.validate(dto(BigDecimal.TEN,
                new Period(NOW.plusDays(2), NOW.plusDays(3)), new Period(NOW.plusDays(1), NOW.plusDays(4)))));
    }
}
