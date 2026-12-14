package it.unicam.hackhub.service;

import it.unicam.hackhub.exception.DomainException;
import it.unicam.hackhub.exception.NotFoundException;
import it.unicam.hackhub.model.Team;
import it.unicam.hackhub.model.dto.requestdto.CreateTeamDTO;
import it.unicam.hackhub.model.dto.response.TeamView;
import it.unicam.hackhub.model.dto.response.UserSummary;
import it.unicam.hackhub.repository.TeamRepository;
import it.unicam.hackhub.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class TeamService {

    private final TeamRepository teamRepository;
    private final UserRepository userRepository;

    public TeamService(TeamRepository teamRepository, UserRepository userRepository) {
        this.teamRepository = teamRepository;
        this.userRepository = userRepository;
    }

    /** Creates a team led by the caller, who becomes its first member. A participant belongs to at most one team. */
    @Transactional
    public TeamView createTeam(Long userId, CreateTeamDTO dto) {
        String name = dto.getName().trim();
        if (teamRepository.existsByName(name)) {
            throw new DomainException("A team with this name already exists");
        }
        if (teamRepository.existsByMemberId(userId)) {
            throw new DomainException("You are already a member of a team");
        }
        return view(teamRepository.save(new Team(name, userId)));
    }

    @Transactional(readOnly = true)
    public TeamView getMyTeam(Long userId) {
        return teamRepository.findByMemberId(userId)
                .map(this::view)
                .orElseThrow(() -> new NotFoundException("You are not a member of a team yet"));
    }

    private TeamView view(Team team) {
        List<UserSummary> members = userRepository.findAllById(team.getMemberIdsSnapshot()).stream()
                .map(UserSummary::from)
                .sorted(Comparator.comparing((UserSummary member) -> !member.id().equals(team.getLeader()))
                        .thenComparing(UserSummary::username))
                .toList();
        return TeamView.from(team, members);
    }
}
