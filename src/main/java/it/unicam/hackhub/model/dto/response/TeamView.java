package it.unicam.hackhub.model.dto.response;

import it.unicam.hackhub.model.Team;

import java.util.List;

public record TeamView(Long id, String name, Long leaderId, List<UserSummary> members) {
    public static TeamView from(Team team, List<UserSummary> members) {
        return new TeamView(team.getId(), team.getName(), team.getLeader(), List.copyOf(members));
    }
}
