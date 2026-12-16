package com.tourneykit.modules.draw.repository;

import com.tourneykit.modules.draw.entity.Stage;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StageRepository extends JpaRepository<Stage, Long> {
    List<Stage> findByTournamentIdOrderByStageOrderAscIdAsc(Long tournamentId);
    List<Stage> findByTournamentIdAndEventIdOrderByStageOrderAscIdAsc(Long tournamentId, Long eventId);
    void deleteByTournamentIdAndEventId(Long tournamentId, Long eventId);
    void deleteByTournamentIdAndEventIdIsNull(Long tournamentId);
}
