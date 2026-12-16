package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.sport.entity.FieldScope;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentRegistrationFieldRepository extends JpaRepository<TournamentRegistrationField, Long> {

    List<TournamentRegistrationField> findByTournamentIdAndArchivedFalseOrderByScopeAscDisplayOrderAscIdAsc(
            Long tournamentId);

    List<TournamentRegistrationField> findByTournamentIdAndArchivedFalseAndEnabledTrueOrderByScopeAscDisplayOrderAscIdAsc(
            Long tournamentId);

    List<TournamentRegistrationField> findByTournamentIdOrderByScopeAscDisplayOrderAscIdAsc(Long tournamentId);

    Optional<TournamentRegistrationField> findByIdAndTournamentId(Long id, Long tournamentId);

    Optional<TournamentRegistrationField> findByTournamentIdAndScopeAndFieldKey(
            Long tournamentId, FieldScope scope, String fieldKey);

    boolean existsByTournamentIdAndScopeAndFieldKeyIgnoreCase(
            Long tournamentId, FieldScope scope, String fieldKey);
}
