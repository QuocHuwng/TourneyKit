package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.TournamentAthlete;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentAthleteRepository extends JpaRepository<TournamentAthlete, Long> {

    Optional<TournamentAthlete> findByTournamentIdAndNormalizedIdentity(Long tournamentId, String normalizedIdentity);

    Optional<TournamentAthlete> findFirstByTournamentIdAndUserId(Long tournamentId, Long userId);

    Optional<TournamentAthlete> findByIdAndTournamentId(Long id, Long tournamentId);

    List<TournamentAthlete> findByTournamentIdOrderByCreatedAtDesc(Long tournamentId);
}
