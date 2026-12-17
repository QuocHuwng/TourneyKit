package com.tourneykit.modules.ai.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.AiChatRequest;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.AiChatResponse;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.ExplainConflictsRequest;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.ExplainConflictsResponse;
import com.tourneykit.modules.ai.service.AiAssistantService;
import com.tourneykit.modules.ai.service.AiConflictExplainerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AiAssistantController {

    private final AiAssistantService aiAssistantService;
    private final AiConflictExplainerService aiConflictExplainerService;

    @PostMapping("/public/tournaments/{code}/ai/chat")
    public ApiResponse<AiChatResponse> publicChat(
            @PathVariable String code,
            @Valid @RequestBody AiChatRequest request,
            Authentication authentication) {
        return ApiResponse.ok(aiAssistantService.chatPublic(code, request, authentication));
    }

    @PostMapping("/tournaments/{tournamentId}/ai/chat")
    public ApiResponse<AiChatResponse> organizerChat(
            @PathVariable Long tournamentId,
            @Valid @RequestBody AiChatRequest request,
            Authentication authentication) {
        return ApiResponse.ok(aiAssistantService.chatOrganizer(
                tournamentId, request, authentication.getName()));
    }

    @PostMapping("/tournaments/{tournamentId}/ai/explain-conflicts")
    public ApiResponse<ExplainConflictsResponse> explainScheduleConflicts(
            @PathVariable Long tournamentId,
            @RequestBody(required = false) ExplainConflictsRequest request,
            Authentication authentication) {
        return ApiResponse.ok(aiConflictExplainerService.explainConflicts(
                tournamentId, request, authentication.getName()));
    }
}
