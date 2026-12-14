package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.ParticipatingTeam;

import java.time.LocalDateTime;
import java.util.List;

/** A team's registration to one hackathon, as seen by its members. */
public record ParticipatingTeamView(
        Long id,
        Long hackathonId,
        Long teamId,
        List<Long> activeMemberIds,
        LocalDateTime registeredAt,
        boolean disqualified,
        int penaltyPoints,
        boolean submitted
) {
    public static ParticipatingTeamView from(ParticipatingTeam participatingTeam, boolean submitted) {
        return new ParticipatingTeamView(participatingTeam.getId(), participatingTeam.getHackathon(),
                participatingTeam.getTeam(), List.copyOf(participatingTeam.getActiveMembers()),
                participatingTeam.getRegisteredAt(), participatingTeam.isDisqualified(),
                participatingTeam.getTotalPenaltyPoints(), submitted);
    }
}
