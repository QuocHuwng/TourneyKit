package com.tourneykit.modules.match.repository;

import com.tourneykit.modules.match.entity.MatchResult;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchResultRepository extends JpaRepository<MatchResult, Long> {
    Optional<MatchResult> findByMatchId(Long matchId);
    List<MatchResult> findByMatchIdIn(Collection<Long> matchIds);
    void deleteByMatchIdIn(Collection<Long> matchIds);
}
