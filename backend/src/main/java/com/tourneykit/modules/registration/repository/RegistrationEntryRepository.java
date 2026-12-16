package com.tourneykit.modules.registration.repository;

import com.tourneykit.modules.registration.entity.RegistrationEntry;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationEntryRepository extends JpaRepository<RegistrationEntry, Long> {

    Optional<RegistrationEntry> findByIdAndTournamentId(Long id, Long tournamentId);

    Optional<RegistrationEntry> findByTeamId(Long teamId);

    List<RegistrationEntry> findByRegistrationIdOrderByIdAsc(Long registrationId);

    long countByTournamentIdAndEventIdAndStatusIn(
            Long tournamentId, Long eventId, Collection<RegistrationEntryStatus> statuses);

    @Query("""
            SELECT e FROM RegistrationEntry e
            JOIN FETCH e.event
            JOIN FETCH e.registration
            WHERE e.tournamentId = :tournamentId
            ORDER BY e.createdAt DESC, e.id DESC
            """)
    List<RegistrationEntry> findAllWithEventAndRegistrationByTournamentId(@Param("tournamentId") Long tournamentId);

    @Query("""
            SELECT e FROM RegistrationEntry e
            JOIN FETCH e.event
            JOIN FETCH e.registration
            WHERE e.tournamentId = :tournamentId AND e.eventId = :eventId
            ORDER BY e.createdAt DESC, e.id DESC
            """)
    List<RegistrationEntry> findAllWithEventAndRegistrationByTournamentIdAndEventId(
            @Param("tournamentId") Long tournamentId,
            @Param("eventId") Long eventId
    );

    @Query("""
            SELECT e FROM RegistrationEntry e
            JOIN FETCH e.event
            WHERE e.registrationId IN :registrationIds
            ORDER BY e.id ASC
            """)
    List<RegistrationEntry> findAllWithEventByRegistrationIdIn(@Param("registrationIds") Collection<Long> registrationIds);
}
