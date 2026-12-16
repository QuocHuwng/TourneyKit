package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.Registration;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

    boolean existsByTournamentId(Long tournamentId);

    Optional<Registration> findByIdAndTournamentId(Long id, Long tournamentId);

    Optional<Registration> findByTournamentIdAndIdempotencyKey(Long tournamentId, String idempotencyKey);

    List<Registration> findByTournamentIdOrderByCreatedAtDesc(Long tournamentId);

    List<Registration> findBySubmittedByUserIdOrderByCreatedAtDesc(Long submittedByUserId);
}
