package com.tourneykit.modules.ai.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.ai.config.AiProperties;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiFeatureType;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiStatusResponse;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiUsageItemDto;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.TournamentAiUsageSummaryResponse;
import com.tourneykit.modules.ai.entity.AiUsage;
import com.tourneykit.modules.ai.repository.AiUsageRepository;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Central AI Foundation Gateway for TourneyKit (Stage C1: T27-T29).
 * All future AI features (C2-C3) MUST flow through this gateway so that:
 * 1. Prompt Injection Guard & Untrusted Data Isolation are always enforced.
 * 2. Per-user & per-tournament Rate Limits + Token Budgets are always enforced.
 * 3. Identical requests hit Caffeine cache (0 extra LLM tokens).
 * 4. Every call is logged in ai_usage for cost & security auditing.
 */
@Service
@RequiredArgsConstructor
public class AiGatewayService {

    private static final String RESPONSE_CACHE_NAME = "aiResponseCache";
    private static final List<String> BILLABLE_STATUSES = List.of("SUCCESS", "OFFLINE_FALLBACK");

    private final AiProperties aiProperties;
    private final PromptSecurityGuard securityGuard;
    private final AiRateLimitService rateLimitService;
    private final AiUsageRepository aiUsageRepository;
    private final TournamentAccessGuard accessGuard;
    private final CacheManager cacheManager;

    public record AiGatewayRequest(
            AiFeatureType featureType,
            Long userId,
            Long tournamentId,
            String featureSystemPrompt,
            String rawUserPrompt,
            String untrustedContextData,
            boolean cacheable
    ) {}

    public record AiGatewayResult(
            String text,
            String sanitizedPrompt,
            String providerMode,
            boolean cacheHit,
            int promptTokens,
            int completionTokens
    ) {}

    public AiStatusResponse getStatus() {
        boolean configured = aiProperties.isApiKeyConfigured();
        String mode = !aiProperties.isEnabled()
                ? "DISABLED"
                : (configured ? "GEMINI_LIVE" : "OFFLINE_FALLBACK");
        return new AiStatusResponse(
                aiProperties.isEnabled(),
                configured,
                mode,
                aiProperties.getModel(),
                aiProperties.getMaxInputChars(),
                aiProperties.getMaxOutputTokens(),
                aiProperties.getMaxRequestsPerUserPerHour(),
                aiProperties.getMaxRequestsPerTournamentPerDay(),
                aiProperties.getMaxDailyTokensPerTournament()
        );
    }

    public TournamentAiUsageSummaryResponse getTournamentUsageSummary(Long tournamentId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);

        long requests24h = aiUsageRepository.countByTournamentIdAndCreatedAtAfterAndStatusIn(
                tournamentId, since, BILLABLE_STATUSES);
        long tokens24h = aiUsageRepository.sumTokensByTournamentSince(tournamentId, since);
        List<AiUsageItemDto> logs = aiUsageRepository.findTop50ByTournamentIdOrderByCreatedAtDesc(tournamentId)
                .stream()
                .map(u -> new AiUsageItemDto(
                        u.getId(),
                        u.getTournamentId(),
                        u.getUserId(),
                        u.getFeatureType(),
                        u.getPromptTokens(),
                        u.getCompletionTokens(),
                        u.getStatus(),
                        u.getCreatedAt()))
                .toList();

        return new TournamentAiUsageSummaryResponse(
                tournamentId,
                requests24h,
                aiProperties.getMaxRequestsPerTournamentPerDay(),
                Math.max(0L, aiProperties.getMaxRequestsPerTournamentPerDay() - requests24h),
                tokens24h,
                aiProperties.getMaxDailyTokensPerTournament(),
                Math.max(0L, aiProperties.getMaxDailyTokensPerTournament() - tokens24h),
                logs
        );
    }

    public AiGatewayResult executeForUser(AiGatewayRequest req, String userEmail) {
        User user = accessGuard.requireUser(userEmail);
        if (req.tournamentId() != null) {
            accessGuard.requireOrganizerOrAdmin(req.tournamentId(), userEmail);
        }
        return execute(new AiGatewayRequest(
                req.featureType(),
                user.getId(),
                req.tournamentId(),
                req.featureSystemPrompt(),
                req.rawUserPrompt(),
                req.untrustedContextData(),
                req.cacheable()
        ));
    }

    public AiGatewayResult execute(AiGatewayRequest req) {
        if (!aiProperties.isEnabled()) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Tính năng AI hiện đang tạm tắt trên hệ thống");
        }

        // 1. Prompt Injection Guard & input sanitization
        String sanitizedPrompt;
        try {
            sanitizedPrompt = securityGuard.validateAndSanitizeUserInput(
                    req.rawUserPrompt(), aiProperties.getMaxInputChars());
        } catch (AppException ex) {
            String blockedHash = rateLimitService.computeRequestHash(
                    req.featureType(), req.tournamentId(), req.rawUserPrompt());
            rateLimitService.recordUsage(
                    req.tournamentId(), req.userId(), req.featureType(), blockedHash, 0, 0, "BLOCKED_INJECTION");
            throw ex;
        }

        String requestHash = rateLimitService.computeRequestHash(
                req.featureType(), req.tournamentId(),
                sanitizedPrompt + "|" + (req.untrustedContextData() != null ? req.untrustedContextData() : ""));

        // 2. Check Response Cache BEFORE spending quota/tokens
        if (req.cacheable() && requestHash != null) {
            Cache cache = cacheManager.getCache(RESPONSE_CACHE_NAME);
            if (cache != null) {
                AiGatewayResult cached = cache.get(requestHash, AiGatewayResult.class);
                if (cached != null) {
                    rateLimitService.recordUsage(
                            req.tournamentId(), req.userId(), req.featureType(), requestHash, 0, 0, "CACHED");
                    return new AiGatewayResult(
                            cached.text(),
                            sanitizedPrompt,
                            cached.providerMode(),
                            true,
                            0,
                            0
                    );
                }
            }
        }

        // 3. Enforce per-user hourly & per-tournament daily rate limits + token budget
        rateLimitService.enforceQuota(req.userId(), req.tournamentId(), req.featureType(), requestHash);

        // 4. Build hardened prompt isolating untrusted context data
        String systemPrompt = securityGuard.buildHardenedSystemPrompt(req.featureSystemPrompt());
        StringBuilder userContent = new StringBuilder();
        if (req.untrustedContextData() != null && !req.untrustedContextData().isBlank()) {
            userContent.append("NGỮ CẢNH DỮ LIỆU GIẢI ĐẤU (READ-ONLY):\n")
                    .append(securityGuard.wrapUntrustedData("tournament_context", req.untrustedContextData()))
                    .append("\n\n");
        }
        userContent.append("YÊU CẦU NGƯỜI DÙNG:\n")
                .append(securityGuard.wrapUntrustedData("user_prompt", sanitizedPrompt));

        // 5. Execute via Gemini API if configured; fall back gracefully on provider error (key/quota/network)
        AiGatewayResult result;
        if (aiProperties.isApiKeyConfigured()) {
            try {
                result = callGeminiApi(systemPrompt, userContent.toString(), sanitizedPrompt);
                rateLimitService.recordUsage(
                        req.tournamentId(), req.userId(), req.featureType(), requestHash,
                        result.promptTokens(), result.completionTokens(), "SUCCESS");
            } catch (Exception ex) {
                int estPromptTokens = Math.max(1, (systemPrompt.length() + userContent.length()) / 4);
                String fallbackReply = "[AI OFFLINE FALLBACK] Không thể kết nối AI provider lúc này; "
                        + "hệ thống chuyển sang câu trả lời dự phòng từ dữ liệu thật.";
                result = new AiGatewayResult(
                        fallbackReply,
                        sanitizedPrompt,
                        "OFFLINE_FALLBACK",
                        false,
                        estPromptTokens,
                        0
                );
                rateLimitService.recordUsage(
                        req.tournamentId(), req.userId(), req.featureType(), requestHash,
                        0, 0, "PROVIDER_FALLBACK");
            }
        } else {
            int estPromptTokens = Math.max(1, (systemPrompt.length() + userContent.length()) / 4);
            String offlineReply = "[AI OFFLINE MODE] Yêu cầu hợp lệ và đã vượt qua kiểm tra bảo mật/giới hạn. "
                    + "Vui lòng cấu hình biến môi trường AI_API_KEY để kích hoạt mô hình "
                    + aiProperties.getModel() + ".";
            int estCompTokens = Math.max(1, offlineReply.length() / 4);
            result = new AiGatewayResult(
                    offlineReply,
                    sanitizedPrompt,
                    "OFFLINE_FALLBACK",
                    false,
                    estPromptTokens,
                    estCompTokens
            );
            rateLimitService.recordUsage(
                    req.tournamentId(), req.userId(), req.featureType(), requestHash,
                    estPromptTokens, estCompTokens, "OFFLINE_FALLBACK");
        }

        // 6. Populate cache for repeated identical requests
        if (req.cacheable() && requestHash != null) {
            Cache cache = cacheManager.getCache(RESPONSE_CACHE_NAME);
            if (cache != null) {
                cache.put(requestHash, result);
            }
        }
        return result;
    }

    private AiGatewayResult callGeminiApi(String systemPrompt, String userContent, String sanitizedPrompt) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = (int) Duration.ofSeconds(Math.max(5, aiProperties.getTimeoutSeconds())).toMillis();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);

        RestClient client = RestClient.builder()
                .baseUrl(aiProperties.getBaseUrl())
                .requestFactory(factory)
                .build();

        Map<String, Object> body = Map.of(
                "system_instruction", Map.of(
                        "parts", List.of(Map.of("text", systemPrompt))
                ),
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(Map.of("text", userContent))
                        )
                ),
                "generationConfig", Map.of(
                        "maxOutputTokens", aiProperties.getMaxOutputTokens(),
                        "temperature", 0.2
                )
        );

        try {
            JsonNode response = client.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/models/{model}:generateContent")
                            .queryParam("key", aiProperties.getApiKey())
                            .build(aiProperties.getModel()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null) {
                throw new AppException(ErrorCode.INTERNAL_ERROR, "Không nhận được phản hồi từ AI provider");
            }
            String text = response.path("candidates").path(0).path("content").path("parts").path(0).path("text")
                    .asText("").trim();
            int promptTokens = response.path("usageMetadata").path("promptTokenCount").asInt(0);
            int completionTokens = response.path("usageMetadata").path("candidatesTokenCount").asInt(0);

            if (text.isEmpty()) {
                text = "AI không trả về nội dung phù hợp cho yêu cầu này.";
            }
            return new AiGatewayResult(text, sanitizedPrompt, "GEMINI_LIVE", false, promptTokens, completionTokens);
        } catch (AppException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AppException(ErrorCode.INTERNAL_ERROR,
                    "Lỗi kết nối AI provider (vui lòng kiểm tra AI_API_KEY hoặc thử lại sau)");
        }
    }
}
