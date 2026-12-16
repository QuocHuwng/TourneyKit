package com.tourneykit.modules.tournament.repository;

import com.tourneykit.modules.tournament.entity.Tournament;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TournamentRepository extends JpaRepository<Tournament, Long> {
    Optional<Tournament> findByCodeIgnoreCase(String code);
    Optional<Tournament> findByInviteCodeIgnoreCase(String inviteCode);
    List<Tournament> findByVisibilityAndStatusNotOrderByCreatedAtDesc(String visibility, String excludedStatus);
    List<Tournament> findByIdInOrderByCreatedAtDesc(List<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Tournament t WHERE t.id = :id")
    Optional<Tournament> findByIdForUpdate(@Param("id") Long id);
}
