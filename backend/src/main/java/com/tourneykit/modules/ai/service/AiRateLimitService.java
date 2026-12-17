package com.tourneykit.modules.ai.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.ai.config.AiProperties;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiFeatureType;
import com.tourneykit.modules.ai.entity.AiUsage;
import com.tourneykit.modules.ai.repository.AiUsageRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * T27 & T29 — DB-backed AI Rate Limiter & Token Cost Guard.
 * Enforces per-user hourly request limits, per-tournament daily request limits,
 * and per-tournament daily token budgets using the ai_usage ledger.
 */
@Service
@RequiredArgsConstructor
public class AiRateLimitService {

    private static final List<String> BILLABLE_STATUSES = List.of("SUCCESS", "OFFLINE_FALLBACK");

    private final AiUsageRepository aiUsageRepository;
    private final AiProperties aiProperties;

    public void enforceQuota(Long userId, Long tournamentId, AiFeatureType featureType, String requestHash) {
        Instant oneHourAgo = Instant.now().minus(1, ChronoUnit.HOURS);
        Instant oneDayAgo = Instant.now().minus(24, ChronoUnit.HOURS);

        if (userId != null) {
            long userCount = aiUsageRepository.countByUserIdAndCreatedAtAfterAndStatusIn(
                    userId, oneHourAgo, BILLABLE_STATUSES);
            if (userCount >= aiProperties.getMaxRequestsPerUserPerHour()) {
                recordUsage(tournamentId, userId, featureType, requestHash, 0, 0, "RATE_LIMITED");
                throw new AppException(ErrorCode.RATE_LIMITED,
                        "Bạn đã vượt quá giới hạn " + aiProperties.getMaxRequestsPerUserPerHour()
                                + " lượt gọi AI/giờ. Vui lòng thử lại sau.");
            }
        }

        if (tournamentId != null) {
            long tourCount = aiUsageRepository.countByTournamentIdAndCreatedAtAfterAndStatusIn(
                    tournamentId, oneDayAgo, BILLABLE_STATUSES);
            if (tourCount >= aiProperties.getMaxRequestsPerTournamentPerDay()) {
                recordUsage(tournamentId, userId, featureType, requestHash, 0, 0, "RATE_LIMITED");
                throw new AppException(ErrorCode.RATE_LIMITED,
                        "Giải đấu đã đạt giới hạn " + aiProperties.getMaxRequestsPerTournamentPerDay()
                                + " lượt gọi AI trong 24 giờ qua.");
            }

            long dailyTokens = aiUsageRepository.sumTokensByTournamentSince(tournamentId, oneDayAgo);
            if (dailyTokens >= aiProperties.getMaxDailyTokensPerTournament()) {
                recordUsage(tournamentId, userId, featureType, requestHash, 0, 0, "TOKEN_BUDGET_EXCEEDED");
                throw new AppException(ErrorCode.RATE_LIMITED,
                        "Giải đấu đã đạt hạn mức ngân sách token AI trong ngày ("
                                + aiProperties.getMaxDailyTokensPerTournament() + " tokens).");
            }
        }
    }

    public AiUsage recordUsage(
            Long tournamentId,
            Long userId,
            AiFeatureType featureType,
            String requestHash,
            int promptTokens,
            int completionTokens,
            String status) {
        return aiUsageRepository.save(AiUsage.builder()
                .tournamentId(tournamentId)
                .userId(userId)
                .featureType(featureType.name())
                .requestHash(requestHash)
                .promptTokens(Math.max(0, promptTokens))
                .completionTokens(Math.max(0, completionTokens))
                .status(status)
                .build());
    }

    public String computeRequestHash(AiFeatureType featureType, Long tournamentId, String normalizedInput) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String raw = featureType.name() + "|" + (tournamentId != null ? tournamentId : "GLOBAL")
                    + "|" + (normalizedInput != null ? normalizedInput : "");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }
}
