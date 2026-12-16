package com.tourneykit.modules.player.repository;

import com.tourneykit.modules.player.entity.TeamMember;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {
    List<TeamMember> findByTeamIdOrderByIdAsc(Long teamId);
}
