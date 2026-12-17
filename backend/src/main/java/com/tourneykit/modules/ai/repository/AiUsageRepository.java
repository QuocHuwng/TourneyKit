package com.tourneykit.modules.ai.repository;

import com.tourneykit.modules.ai.entity.AiUsage;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiUsageRepository extends JpaRepository<AiUsage, Long> {
    List<AiUsage> findTop100ByOrderByCreatedAtDesc();

    List<AiUsage> findTop50ByTournamentIdOrderByCreatedAtDesc(Long tournamentId);

    long countByUserIdAndCreatedAtAfterAndStatusIn(
            Long userId, Instant after, Collection<String> statuses);

    long countByTournamentIdAndCreatedAtAfterAndStatusIn(
            Long tournamentId, Instant after, Collection<String> statuses);

    @Query("SELECT COALESCE(SUM(a.promptTokens + a.completionTokens), 0) "
            + "FROM AiUsage a WHERE a.tournamentId = :tournamentId "
            + "AND a.createdAt >= :after AND a.status = 'SUCCESS'")
    long sumTokensByTournamentSince(
            @Param("tournamentId") Long tournamentId,
            @Param("after") Instant after);
}
