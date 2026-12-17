package com.tourneykit.modules.ai.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiFeatureType;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiGuardCheckRequest;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiGuardCheckResponse;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiStatusResponse;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.TournamentAiUsageSummaryResponse;
import com.tourneykit.modules.ai.service.AiGatewayService;
import com.tourneykit.modules.ai.service.AiGatewayService.AiGatewayRequest;
import com.tourneykit.modules.ai.service.AiGatewayService.AiGatewayResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AiFoundationController {

    private final AiGatewayService aiGatewayService;

    @GetMapping("/ai/status")
    public ApiResponse<AiStatusResponse> getStatus() {
        return ApiResponse.ok(aiGatewayService.getStatus());
    }

    @GetMapping("/tournaments/{tournamentId}/ai/usage")
    public ApiResponse<TournamentAiUsageSummaryResponse> getTournamentUsage(
            @PathVariable Long tournamentId,
            Authentication authentication) {
        return ApiResponse.ok(aiGatewayService.getTournamentUsageSummary(
                tournamentId, authentication.getName()));
    }

    @PostMapping("/ai/guard-check")
    public ApiResponse<AiGuardCheckResponse> guardCheck(
            @Valid @RequestBody AiGuardCheckRequest request,
            Authentication authentication) {
        AiGatewayResult res = aiGatewayService.executeForUser(
                new AiGatewayRequest(
                        AiFeatureType.HEALTH_PROBE,
                        null,
                        request.tournamentId(),
                        "Kiểm tra kết nối và bảo mật AI Foundation (chế độ chỉ đọc).",
                        request.prompt(),
                        null,
                        true
                ),
                authentication.getName()
        );
        return ApiResponse.ok(new AiGuardCheckResponse(
                true,
                res.sanitizedPrompt(),
                res.providerMode(),
                res.cacheHit(),
                res.promptTokens(),
                res.completionTokens(),
                res.text()
        ));
    }
}
