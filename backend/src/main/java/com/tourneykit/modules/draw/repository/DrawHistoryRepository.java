package com.tourneykit.modules.draw.repository;

import com.tourneykit.modules.draw.entity.DrawHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DrawHistoryRepository extends JpaRepository<DrawHistory, Long> {
    List<DrawHistory> findByTournamentIdOrderByDrawnAtDescIdDesc(Long tournamentId);
    List<DrawHistory> findByTournamentIdAndEventIdOrderByDrawnAtDescIdDesc(Long tournamentId, Long eventId);
}
