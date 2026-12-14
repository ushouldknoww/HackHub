package it.unicam.hackhub.ranking;

import it.unicam.hackhub.model.enums.RankingPolicy;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Orders candidates according to a hackathon's {@link RankingPolicy}. Both the winner declaration and
 * the public leaderboard use this single ordering, so the declared winner is always ranked first.
 */
@Service
public class RankingService {

    private final Map<RankingPolicy, RankingStrategy> strategies = new EnumMap<>(RankingPolicy.class);

    public RankingService(List<RankingStrategy> availableStrategies) {
        for (RankingStrategy strategy : availableStrategies) {
            if (strategies.put(strategy.policy(), strategy) != null) {
                throw new IllegalStateException("Duplicate ranking strategy for policy " + strategy.policy());
            }
        }
        for (RankingPolicy policy : RankingPolicy.values()) {
            if (!strategies.containsKey(policy)) {
                throw new IllegalStateException("No ranking strategy registered for policy " + policy);
            }
        }
    }

    /**
     * Returns the candidates sorted best first. A final tie-break on the participating team id makes
     * the result deterministic even when every policy criterion is equal.
     */
    public List<RankingCandidate> rank(RankingPolicy policy, Collection<RankingCandidate> candidates) {
        Comparator<RankingCandidate> ordering = strategies.get(policy).comparator()
                .thenComparing(RankingCandidate::participatingTeamId);
        return candidates.stream().sorted(ordering).toList();
    }
}
