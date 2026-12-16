package com.tourneykit.modules.standing.repository;

import com.tourneykit.modules.standing.entity.RankingRule;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RankingRuleRepository extends JpaRepository<RankingRule, Long> {
    Optional<RankingRule> findByTournamentId(Long tournamentId);
}
