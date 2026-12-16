package com.tourneykit.modules.registration.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment.RoleType;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.TournamentRoleRepository;
import com.tourneykit.modules.player.entity.TeamMember;
import com.tourneykit.modules.player.repository.TeamMemberRepository;
import com.tourneykit.modules.registration.dto.RegisterTeamRequest;
import com.tourneykit.modules.registration.dto.TeamResponse;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RegistrationService {

    private final TournamentRepository tournamentRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TournamentRoleRepository tournamentRoleRepository;
    private final TournamentAccessGuard accessGuard;
    private final AuditService auditService;

    @Transactional
    public TeamResponse registerByInviteCode(
            String inviteCode, RegisterTeamRequest req, String userEmail) {
        User captain = accessGuard.requireUser(userEmail);
        Tournament tournament = tournamentRepository.findByInviteCodeIgnoreCase(inviteCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Mã mời giải đấu không hợp lệ"));

        if (!"REGISTRATION".equalsIgnoreCase(tournament.getStatus())
                && !"DRAFT".equalsIgnoreCase(tournament.getStatus())) {
            throw new AppException(ErrorCode.CONFLICT, "Giải đấu đã bốc thăm hoặc đang diễn ra, không thể đăng ký thêm đội");
        }
        if (teamRepository.existsByTournamentIdAndNameIgnoreCase(tournament.getId(), req.teamName().trim())) {
            throw new AppException(ErrorCode.CONFLICT, "Tên đội đã tồn tại trong giải đấu này");
        }

        Team team = teamRepository.save(Team.builder()
                .tournamentId(tournament.getId())
                .name(req.teamName().trim())
                .captainUserId(captain.getId())
                .captainName(req.captainName().trim())
                .captainEmail(req.captainEmail().trim().toLowerCase())
                .registrationStatus("PENDING")
                .build());

        if (req.players() != null) {
            for (RegisterTeamRequest.PlayerInput p : req.players()) {
                teamMemberRepository.save(TeamMember.builder()
                        .teamId(team.getId())
                        .fullName(p.fullName().trim())
                        .jerseyNumber(p.jerseyNumber())
                        .position(p.position())
                        .captain(Boolean.TRUE.equals(p.captain()))
                        .build());
            }
        }

        if (tournamentRoleRepository.findByTournamentIdAndUserId(tournament.getId(), captain.getId()).isEmpty()) {
            tournamentRoleRepository.save(TournamentRoleAssignment.builder()
                    .tournamentId(tournament.getId())
                    .userId(captain.getId())
                    .role(RoleType.CAPTAIN)
                    .build());
        }

        return toResponse(team);
    }

    public List<TeamResponse> listTeamsForOrganizer(Long tournamentId, String organizerEmail) {
        accessGuard.requireOrganizer(tournamentId, organizerEmail);
        return teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public TeamResponse approveTeam(Long tournamentId, Long teamId, String organizerEmail) {
        return updateRegistrationStatus(tournamentId, teamId, "APPROVED", "Duyệt hồ sơ đăng ký đội", organizerEmail);
    }

    @Transactional
    public TeamResponse rejectTeam(Long tournamentId, Long teamId, String organizerEmail) {
        return updateRegistrationStatus(tournamentId, teamId, "REJECTED", "Từ chối hồ sơ đăng ký đội", organizerEmail);
    }

    public List<TeamResponse> listMyTeams(String userEmail) {
        User user = accessGuard.requireUser(userEmail);
        return teamRepository.findByCaptainUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public TeamResponse addPlayer(Long teamId, RegisterTeamRequest.PlayerInput input, String userEmail) {
        User user = accessGuard.requireUser(userEmail);
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy đội"));
        if (team.getEntryType() != null && team.getEntryType() != ParticipationType.TEAM) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Không thể thêm thành viên vào suất đăng ký cá nhân hoặc đôi");
        }

        boolean isCaptain = user.getId().equals(team.getCaptainUserId());
        boolean isOrganizer = tournamentRoleRepository.existsByTournamentIdAndUserIdAndRole(
                team.getTournamentId(), user.getId(), RoleType.ORGANIZER);
        if (!isCaptain && !isOrganizer) {
            throw new AppException(ErrorCode.FORBIDDEN, "Chỉ Đội trưởng hoặc Ban tổ chức mới được thêm thành viên");
        }

        teamMemberRepository.save(TeamMember.builder()
                .teamId(team.getId())
                .fullName(input.fullName().trim())
                .jerseyNumber(input.jerseyNumber())
                .position(input.position())
                .captain(Boolean.TRUE.equals(input.captain()))
                .build());
        return toResponse(team);
    }

    private TeamResponse updateRegistrationStatus(
            Long tournamentId, Long teamId, String status, String auditAction, String organizerEmail) {
        User organizer = accessGuard.requireOrganizer(tournamentId, organizerEmail);
        Team team = teamRepository.findByIdAndTournamentId(teamId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy đội trong giải đấu"));

        team.setRegistrationStatus(status);
        Team saved = teamRepository.save(team);
        auditService.record(tournamentId, organizer, auditAction, "TEAM", saved.getName(), "INFO");
        return toResponse(saved);
    }

    private TeamResponse toResponse(Team team) {
        List<TeamResponse.PlayerDto> players = teamMemberRepository.findByTeamIdOrderByIdAsc(team.getId())
                .stream()
                .map(m -> new TeamResponse.PlayerDto(
                        m.getId(), m.getFullName(), m.getJerseyNumber(), m.getPosition(), m.isCaptain()))
                .toList();
        return new TeamResponse(
                team.getId(),
                team.getTournamentId(),
                team.getName(),
                team.getCaptainName(),
                team.getCaptainEmail(),
                team.getRegistrationStatus(),
                team.getSeedNumber(),
                team.getGroupId(),
                players
        );
    }
}
