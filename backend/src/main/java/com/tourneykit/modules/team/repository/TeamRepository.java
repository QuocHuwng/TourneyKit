package com.tourneykit.modules.team.repository;

import com.tourneykit.modules.team.entity.Team;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamRepository extends JpaRepository<Team, Long> {
    boolean existsByTournamentIdAndNameIgnoreCase(Long tournamentId, String name);
    List<Team> findByTournamentIdOrderByCreatedAtDesc(Long tournamentId);
    List<Team> findByTournamentIdAndEventIdOrderByCreatedAtDesc(Long tournamentId, Long eventId);
    List<Team> findByCaptainUserIdOrderByCreatedAtDesc(Long captainUserId);
    Optional<Team> findByIdAndTournamentId(Long id, Long tournamentId);
    Optional<Team> findByIdAndTournamentIdAndEventId(Long id, Long tournamentId, Long eventId);
}
