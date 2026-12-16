package com.tourneykit.modules.auth.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditLog;
import com.tourneykit.infrastructure.audit.AuditLogRepository;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.ai.entity.AiUsage;
import com.tourneykit.modules.ai.repository.AiUsageRepository;
import com.tourneykit.modules.auth.dto.AdminDtos;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.UserRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminService {

    private final UserRepository userRepository;
    private final TournamentRepository tournamentRepository;
    private final AiUsageRepository aiUsageRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;

    public AdminDtos.AdminOverviewResponse getOverview() {
        List<User> users = userRepository.findAll();
        List<Tournament> tournaments = tournamentRepository.findAll();
        List<AiUsage> aiLogs = aiUsageRepository.findAll();

        long activeUsers = users.stream().filter(User::isActive).count();
        long publicTournaments = tournaments.stream()
                .filter(t -> "PUBLIC".equalsIgnoreCase(t.getVisibility()))
                .count();
        long totalTokens = aiLogs.stream()
                .mapToLong(a -> (long) a.getPromptTokens() + a.getCompletionTokens())
                .sum();

        return new AdminDtos.AdminOverviewResponse(
                users.size(),
                activeUsers,
                tournaments.size(),
                publicTournaments,
                aiLogs.size(),
                totalTokens,
                auditLogRepository.count()
        );
    }

    public List<AdminDtos.AdminUserItem> listUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(u -> new AdminDtos.AdminUserItem(
                        u.getId(), u.getFullName(), u.getEmail(),
                        u.getSystemRole(), u.isActive(), u.isEmailVerified(), u.getCreatedAt()))
                .toList();
    }

    @Transactional
    public AdminDtos.AdminUserItem updateUserStatus(Long userId, boolean active, String adminEmail) {
        User admin = userRepository.findByEmailIgnoreCase(adminEmail)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy tài khoản"));

        if (target.getId().equals(admin.getId()) && !active) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Không thể tự khóa tài khoản Quản trị viên đang đăng nhập");
        }

        target.setActive(active);
        User saved = userRepository.save(target);
        auditService.record(null, admin,
                active ? "Mở khóa tài khoản người dùng" : "Khóa tài khoản người dùng",
                "USER", saved.getEmail(), active ? "INFO" : "CRITICAL");

        return new AdminDtos.AdminUserItem(
                saved.getId(), saved.getFullName(), saved.getEmail(),
                saved.getSystemRole(), saved.isActive(), saved.isEmailVerified(), saved.getCreatedAt());
    }

    public List<AdminDtos.AdminTournamentItem> listTournaments() {
        return tournamentRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(t -> new AdminDtos.AdminTournamentItem(
                        t.getId(), t.getCode(), t.getInviteCode(), t.getTitle(),
                        t.getSport(), t.getVisibility(), t.getStatus(), t.isLocked(),
                        t.getCreatedBy(), t.getCreatedAt()))
                .toList();
    }

    @Transactional
    public AdminDtos.AdminTournamentItem updateTournamentVisibility(
            Long tournamentId, String visibility, String adminEmail) {
        User admin = userRepository.findByEmailIgnoreCase(adminEmail)
                .orElseThrow(() -> new AppException(ErrorCode.UNAUTHORIZED));
        Tournament t = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        String normalized = "INTERNAL".equalsIgnoreCase(visibility) ? "INTERNAL" : "PUBLIC";
        t.setVisibility(normalized);
        Tournament saved = tournamentRepository.save(t);
        auditService.record(saved.getId(), admin,
                "Admin đổi chế độ hiển thị giải sang " + normalized,
                "TOURNAMENT", saved.getTitle(), "WARNING");

        return new AdminDtos.AdminTournamentItem(
                saved.getId(), saved.getCode(), saved.getInviteCode(), saved.getTitle(),
                saved.getSport(), saved.getVisibility(), saved.getStatus(), saved.isLocked(),
                saved.getCreatedBy(), saved.getCreatedAt());
    }

    public List<AiUsage> listAiUsage() {
        return aiUsageRepository.findTop100ByOrderByCreatedAtDesc();
    }

    public List<AuditLog> listAuditLogs() {
        return auditLogRepository.findTop100ByOrderByCreatedAtDesc();
    }
}
