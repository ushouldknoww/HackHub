package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.Hackathon;
import it.unicam.hackhub.model.enums.HackathonStatus;
import it.unicam.hackhub.model.enums.PrizeStatus;
import it.unicam.hackhub.model.enums.RankingPolicy;
import it.unicam.hackhub.model.valueobjs.Period;

import java.math.BigDecimal;
import java.util.List;

public record PublicHackathonView(
        Long id,
        String name,
        String type,
        String location,
        boolean online,
        BigDecimal prize,
        int maxTeamSize,
        String regulation,
        Long organizer,
        Long judge,
        List<Long> mentors,
        Period subscriptionDates,
        Period dates,
        String delivery,
        RankingPolicy rankingPolicy,
        HackathonStatus status,
        Long winnerParticipatingTeamId,
        PrizeStatus prizeStatus
) {
    public static PublicHackathonView from(Hackathon hackathon) {
        return new PublicHackathonView(
                hackathon.getId(), hackathon.getName(), hackathon.getType(), hackathon.getLocation(),
                hackathon.isOnline(), hackathon.getPrize(), hackathon.getMaxTeamSize(), hackathon.getRegulation(),
                hackathon.getOrganizer(), hackathon.getJudge(), List.copyOf(hackathon.getMentors()),
                hackathon.getSubscriptionDates(), hackathon.getDates(), hackathon.getDelivery(),
                hackathon.getRankingPolicy(), hackathon.getStatus(), hackathon.getWinnerParticipatingTeamId(),
                hackathon.getPrizeStatus());
    }
}
