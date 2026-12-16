package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.RegistrationUniqueClaim;
import com.tourneykit.modules.sport.entity.UniqueScope;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationUniqueClaimRepository extends JpaRepository<RegistrationUniqueClaim, Long> {

    List<RegistrationUniqueClaim> findByEntryId(Long entryId);

    boolean existsByTournamentIdAndUniqueScopeAndScopeRefIdAndFieldKeyAndNormalizedValueAndActiveGuard(
            Long tournamentId,
            UniqueScope uniqueScope,
            Long scopeRefId,
            String fieldKey,
            String normalizedValue,
            Byte activeGuard
    );

    Optional<RegistrationUniqueClaim> findByTournamentIdAndUniqueScopeAndScopeRefIdAndFieldKeyAndNormalizedValueAndActiveGuard(
            Long tournamentId,
            UniqueScope uniqueScope,
            Long scopeRefId,
            String fieldKey,
            String normalizedValue,
            Byte activeGuard
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE RegistrationUniqueClaim c SET c.activeGuard = :activeGuard WHERE c.entryId = :entryId")
    int updateActiveGuardByEntryId(@Param("entryId") Long entryId, @Param("activeGuard") Byte activeGuard);
}
