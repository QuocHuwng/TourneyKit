package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.TournamentEvent;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TournamentEventRepository extends JpaRepository<TournamentEvent, Long> {

    List<TournamentEvent> findByTournamentIdOrderByDisplayOrderAscIdAsc(Long tournamentId);

    List<TournamentEvent> findByTournamentIdAndActiveTrueOrderByDisplayOrderAscIdAsc(Long tournamentId);

    Optional<TournamentEvent> findByIdAndTournamentId(Long id, Long tournamentId);

    Optional<TournamentEvent> findByTournamentIdAndEventCodeIgnoreCase(Long tournamentId, String eventCode);

    boolean existsByTournamentIdAndEventCodeIgnoreCase(Long tournamentId, String eventCode);

    /**
     * Pessimistic write lock ordered by event ID ascending to prevent deadlocks
     * when concurrent multi-event submissions lock overlapping sets of events.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM TournamentEvent e WHERE e.tournamentId = :tournamentId AND e.id IN :eventIds ORDER BY e.id ASC")
    List<TournamentEvent> findAllByTournamentIdAndIdInForUpdate(
            @Param("tournamentId") Long tournamentId,
            @Param("eventIds") Collection<Long> eventIds
    );
}
