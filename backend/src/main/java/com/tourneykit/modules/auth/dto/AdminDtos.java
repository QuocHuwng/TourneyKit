package com.tourneykit.modules.auth.dto;

import java.time.Instant;

public final class AdminDtos {

    private AdminDtos() {}

    public record AdminOverviewResponse(
            long totalUsers,
            long activeUsers,
            long totalTournaments,
            long publicTournaments,
            long totalAiCalls,
            long totalAiTokens,
            long totalAuditLogs
    ) {}

    public record AdminUserItem(
            Long id,
            String fullName,
            String email,
            String systemRole,
            boolean active,
            boolean emailVerified,
            Instant createdAt
    ) {}

    public record AdminTournamentItem(
            Long id,
            String code,
            String inviteCode,
            String title,
            String sport,
            String visibility,
            String status,
            boolean locked,
            Long createdBy,
            Instant createdAt
    ) {}

    public record UpdateUserStatusRequest(boolean active) {}

    public record UpdateTournamentVisibilityRequest(String visibility) {}
}
