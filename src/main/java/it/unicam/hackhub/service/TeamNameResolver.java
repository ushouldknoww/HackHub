package it.unicam.hackhub.service;

import it.unicam.hackhub.model.ParticipatingTeam;
import it.unicam.hackhub.model.Team;
import it.unicam.hackhub.repository.ParticipatingTeamRepository;
import it.unicam.hackhub.repository.TeamRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Resolves display names for participating teams with two queries, whatever the number of teams. */
@Component
public class TeamNameResolver {

    private final ParticipatingTeamRepository participatingTeamRepository;
    private final TeamRepository teamRepository;

    public TeamNameResolver(ParticipatingTeamRepository participatingTeamRepository, TeamRepository teamRepository) {
        this.participatingTeamRepository = participatingTeamRepository;
        this.teamRepository = teamRepository;
    }

    /** Maps each participating-team id to its team name. */
    public Map<Long, String> byParticipatingTeamId(Collection<Long> participatingTeamIds) {
        if (participatingTeamIds.isEmpty()) {
            return Map.of();
        }
        List<ParticipatingTeam> participants = participatingTeamRepository.findAllById(participatingTeamIds);
        Map<Long, String> teamNames = teamRepository
                .findAllById(participants.stream().map(ParticipatingTeam::getTeam).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName));
        Map<Long, String> result = new HashMap<>();
        for (ParticipatingTeam participant : participants) {
            result.put(participant.getId(), teamNames.get(participant.getTeam()));
        }
        return result;
    }

    public String byParticipatingTeamId(Long participatingTeamId) {
        return byParticipatingTeamId(List.of(participatingTeamId)).get(participatingTeamId);
    }
}
