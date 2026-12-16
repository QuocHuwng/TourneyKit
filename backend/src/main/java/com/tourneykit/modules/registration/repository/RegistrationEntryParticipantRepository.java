package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.RegistrationEntryParticipant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationEntryParticipantRepository extends JpaRepository<RegistrationEntryParticipant, Long> {

    List<RegistrationEntryParticipant> findByEntryIdOrderByIdAsc(Long entryId);

    @Query("""
            SELECT p FROM RegistrationEntryParticipant p
            JOIN FETCH p.athlete
            WHERE p.entryId IN :entryIds
            ORDER BY p.entryId ASC, p.id ASC
            """)
    List<RegistrationEntryParticipant> findAllWithAthleteByEntryIdIn(@Param("entryIds") Collection<Long> entryIds);

    boolean existsByTournamentIdAndEventIdAndAthleteIdAndActiveGuard(
            Long tournamentId, Long eventId, Long athleteId, Byte activeGuard);

    boolean existsByEntryIdAndAthleteIdAndActiveGuard(
            Long entryId, Long athleteId, Byte activeGuard);

    long countByTournamentIdAndAthleteIdAndActiveGuard(
            Long tournamentId, Long athleteId, Byte activeGuard);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE RegistrationEntryParticipant p SET p.activeGuard = :activeGuard WHERE p.entryId = :entryId")
    int updateActiveGuardByEntryId(@Param("entryId") Long entryId, @Param("activeGuard") Byte activeGuard);
}
