package com.tourneykit.modules.draw.repository;

import com.tourneykit.modules.draw.entity.TournamentGroup;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentGroupRepository extends JpaRepository<TournamentGroup, Long> {
    List<TournamentGroup> findByTournamentIdOrderByDisplayOrderAscIdAsc(Long tournamentId);
    List<TournamentGroup> findByTournamentIdAndEventIdOrderByDisplayOrderAscIdAsc(Long tournamentId, Long eventId);
    List<TournamentGroup> findByStageIdOrderByDisplayOrderAscIdAsc(Long stageId);
    void deleteByTournamentIdAndEventId(Long tournamentId, Long eventId);
    void deleteByTournamentIdAndEventIdIsNull(Long tournamentId);
}
