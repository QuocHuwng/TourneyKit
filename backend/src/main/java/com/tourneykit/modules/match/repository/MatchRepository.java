package com.tourneykit.modules.match.repository;

import com.tourneykit.modules.match.entity.Match;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MatchRepository extends JpaRepository<Match, Long> {
    Optional<Match> findByIdAndTournamentId(Long id, Long tournamentId);
    List<Match> findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(Long tournamentId);
    List<Match> findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(Long tournamentId, Long eventId);
    List<Match> findByStageIdOrderByRoundNumberAscMatchOrderAscIdAsc(Long stageId);
    boolean existsByTournamentIdAndEventIdAndStatus(Long tournamentId, Long eventId, String status);
    boolean existsByTournamentIdAndEventIdIsNullAndStatus(Long tournamentId, String status);
    boolean existsByTournamentIdAndStatus(Long tournamentId, String status);
    boolean existsByTournamentIdAndEventId(Long tournamentId, Long eventId);
    boolean existsByTournamentIdAndEventIdIsNull(Long tournamentId);
    List<Match> findByIdIn(Collection<Long> ids);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Match m SET m.nextMatchId = NULL, m.nextMatchSlot = NULL WHERE m.tournamentId = :tournamentId AND m.eventId = :eventId")
    int clearNextMatchLinksByTournamentIdAndEventId(@Param("tournamentId") Long tournamentId, @Param("eventId") Long eventId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Match m SET m.nextMatchId = NULL, m.nextMatchSlot = NULL WHERE m.tournamentId = :tournamentId AND m.eventId IS NULL")
    int clearNextMatchLinksByTournamentIdAndEventIdIsNull(@Param("tournamentId") Long tournamentId);

    void deleteByTournamentIdAndEventId(Long tournamentId, Long eventId);
    void deleteByTournamentIdAndEventIdIsNull(Long tournamentId);
}
