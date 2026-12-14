package it.unicam.hackhub.model;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.model.enums.PrizeStatus;
import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.model.valueobjs.Period;
import it.unicam.hackhub.model.valueobjs.PrizePayout;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "hackathons", indexes = {
        @Index(name = "idx_hackathon_status", columnList = "status"),
        @Index(name = "idx_hackathon_start", columnList = "event_start_at")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Hackathon {

    private static final int MAX_FAILURE_REASON_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String type;

    @Column
    private String location;

    @Column(name = "is_online", nullable = false)
    private boolean online;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal prize;

    @Column(name = "max_team_size", nullable = false)
    private int maxTeamSize;

    @Column(nullable = false, length = 2000)
    private String regulation;

    @Column(name = "organizer_id", nullable = false)
    private Long organizer;

    @Column(name = "judge_id", nullable = false)
    private Long judge;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "hackathon_mentors",
            joinColumns = @JoinColumn(name = "hackathon_id")
    )
    @Column(name = "staff_profile_id", nullable = false)
    private List<Long> mentors = new ArrayList<>();

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "startAt", column = @Column(name = "sub_start_at")),
            @AttributeOverride(name = "endAt", column = @Column(name = "sub_end_at"))
    })
    private Period subscriptionDates;

    @Column(nullable = false)
    private String delivery;

    @Enumerated(EnumType.STRING)
    @Column(name = "ranking_policy", nullable = false, length = 80)
    private RankingPolicy rankingPolicy;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "startAt", column = @Column(name = "event_start_at")),
            @AttributeOverride(name = "endAt", column = @Column(name = "event_end_at"))
    })
    private Period dates;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private HackathonStatus status;

    @Column(name = "winner_participating_team_id")
    private Long winnerParticipatingTeamId;

    @Embedded
    private PrizePayout prizePayout;

    public Hackathon(
            String name,
            String type,
            String location,
            boolean online,
            BigDecimal prize,
            int maxTeamSize,
            String regulation,
            Long organizerId,
            Long judgeId,
            List<Long> mentorIds,
            String delivery,
            RankingPolicy rankingPolicy,
            Period subscriptionDates,
            Period dates
    ) {
        this.name = name;
        this.type = type;
        this.location = location;
        this.online = online;
        this.prize = prize != null ? prize : BigDecimal.ZERO;
        this.maxTeamSize = maxTeamSize;
        this.regulation = regulation;
        this.organizer = organizerId;
        this.judge = judgeId;
        this.mentors = mentorIds != null ? new ArrayList<>(mentorIds) : new ArrayList<>();
        this.delivery = delivery;
        this.rankingPolicy = rankingPolicy;
        this.subscriptionDates = subscriptionDates;
        this.dates = dates;
        this.status = HackathonStatus.IN_REGISTRATION;
    }

    /** True while teams may register: status is open and {@code now} falls inside the registration window. */
    public boolean acceptsRegistrationsAt(LocalDateTime now) {
        return this.status == HackathonStatus.IN_REGISTRATION
                && this.subscriptionDates != null
                && !now.isBefore(this.subscriptionDates.getStartAt())
                && !now.isAfter(this.subscriptionDates.getEndAt());
    }

    /** Close participant registration and move the event to its scheduled, ready state. */
    public void closeRegistration() {
        requireStatus(HackathonStatus.IN_REGISTRATION,
                "Registration can only be closed while the hackathon is open for registration");
        this.status = HackathonStatus.READY_TO_START;
    }

    /** Begin the live event, only once its scheduled start time has been reached. */
    public void start(LocalDateTime now) {
        requireStatus(HackathonStatus.READY_TO_START, "A hackathon must be ready before it can start");
        if (now.isBefore(this.dates.getStartAt())) {
            throw new DomainException("The scheduled event start time has not been reached");
        }
        this.status = HackathonStatus.RUNNING;
    }

    /** Open the evaluation phase, only once the event's scheduled end time has been reached. */
    public void startEvaluation(LocalDateTime now) {
        requireStatus(HackathonStatus.RUNNING, "Only a running hackathon can enter evaluation");
        if (now.isBefore(this.dates.getEndAt())) {
            throw new DomainException("The scheduled event end time has not been reached");
        }
        this.status = HackathonStatus.IN_EVALUATION;
    }

    /** Close the evaluation phase; the final leaderboard becomes public. */
    public void close() {
        requireStatus(HackathonStatus.IN_EVALUATION, "A hackathon can only be closed after evaluation");
        this.status = HackathonStatus.CLOSED;
    }

    public void declareWinner(Long participatingTeamId) {
        requireStatus(HackathonStatus.CLOSED, "The hackathon must be closed before a winner is declared");
        if (this.winnerParticipatingTeamId != null) {
            throw new DomainException("A winner has already been declared for this hackathon");
        }
        this.winnerParticipatingTeamId = participatingTeamId;
        this.prizePayout = new PrizePayout(PrizeStatus.NOT_PAID, null, null, null);
    }

    public PrizeStatus getPrizeStatus() {
        return this.prizePayout != null ? this.prizePayout.getStatus() : null;
    }

    public boolean hasPrize() {
        return this.prize.signum() > 0;
    }

    public void confirmPrizePaid(String providerRef, LocalDateTime paidAt) {
        this.prizePayout = new PrizePayout(PrizeStatus.PAID, paidAt, providerRef, null);
    }

    public void markPrizeFailed(String failureReason, LocalDateTime attemptedAt) {
        String reason = failureReason != null && failureReason.length() > MAX_FAILURE_REASON_LENGTH
                ? failureReason.substring(0, MAX_FAILURE_REASON_LENGTH)
                : failureReason;
        this.prizePayout = new PrizePayout(PrizeStatus.FAILED, attemptedAt, null, reason);
    }

    private void requireStatus(HackathonStatus expected, String message) {
        if (this.status != expected) {
            throw new DomainException(message);
        }
    }
}
