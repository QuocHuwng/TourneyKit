package com.tourneykit.modules.auth.repository;

import com.tourneykit.modules.auth.entity.TournamentRoleAssignment;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment.RoleType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TournamentRoleRepository extends JpaRepository<TournamentRoleAssignment, Long> {
    Optional<TournamentRoleAssignment> findByTournamentIdAndUserId(Long tournamentId, Long userId);
    boolean existsByTournamentIdAndUserIdAndRole(Long tournamentId, Long userId, RoleType role);
    List<TournamentRoleAssignment> findByUserIdAndRole(Long userId, RoleType role);
}
