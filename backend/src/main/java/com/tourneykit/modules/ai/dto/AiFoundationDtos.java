package com.tourneykit.modules.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class AiFoundationDtos {

    private AiFoundationDtos() {}

    public enum AiFeatureType {
        QA_ASSISTANT,
        CONFLICT_EXPLAINER,
        TEAM_IMPORT,
        TOURNAMENT_GENERATOR,
        SCORE_PARSER,
        HEALTH_PROBE
    }

    public record AiStatusResponse(
            boolean enabled,
            boolean providerConfigured,
            String providerMode,
            String model,
            int maxInputChars,
            int maxOutputTokens,
            int maxRequestsPerUserPerHour,
            int maxRequestsPerTournamentPerDay,
            long maxDailyTokensPerTournament
    ) {}

    public record AiUsageItemDto(
            Long id,
            Long tournamentId,
            Long userId,
            String featureType,
            int promptTokens,
            int completionTokens,
            String status,
            Instant createdAt
    ) {}

    public record TournamentAiUsageSummaryResponse(
            Long tournamentId,
            long requestsLast24h,
            int dailyRequestLimit,
            long remainingRequests,
            long tokensLast24h,
            long dailyTokenLimit,
            long remainingTokens,
            List<AiUsageItemDto> recentLogs
    ) {}

    public record AiGuardCheckRequest(
            @NotBlank(message = "Nội dung kiểm tra không được để trống")
            @Size(max = 4000, message = "Nội dung kiểm tra vượt quá giới hạn")
            String prompt,
            Long tournamentId
    ) {}

    public record AiGuardCheckResponse(
            boolean allowed,
            String sanitizedPrompt,
            String providerMode,
            boolean cacheHit,
            int promptTokens,
            int completionTokens,
            String reply
    ) {}
}
