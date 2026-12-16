package com.tourneykit.modules.tournament.repository;

import com.tourneykit.modules.tournament.entity.Venue;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VenueRepository extends JpaRepository<Venue, Long> {
    List<Venue> findByTournamentIdOrderByIdAsc(Long tournamentId);
    List<Venue> findByTournamentIdAndActiveTrueOrderByIdAsc(Long tournamentId);
    Optional<Venue> findByIdAndTournamentId(Long id, Long tournamentId);
}
