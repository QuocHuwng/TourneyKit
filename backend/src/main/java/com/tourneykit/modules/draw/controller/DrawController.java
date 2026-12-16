package com.tourneykit.modules.draw.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.draw.dto.DrawDtos.DrawHistoryResponse;
import com.tourneykit.modules.draw.dto.DrawDtos.DrawTeamDto;
import com.tourneykit.modules.draw.dto.DrawDtos.ExecuteDrawRequest;
import com.tourneykit.modules.draw.dto.DrawDtos.ExecuteDrawResponse;
import com.tourneykit.modules.draw.dto.DrawDtos.MatchDto;
import com.tourneykit.modules.draw.service.DrawAndMatchService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}")
@RequiredArgsConstructor
public class DrawController {

    private final DrawAndMatchService drawAndMatchService;

    @GetMapping("/draw/candidates")
    public ApiResponse<List<DrawTeamDto>> listCandidates(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            Authentication authentication) {
        return ApiResponse.ok(drawAndMatchService.listApprovedCandidates(
                tournamentId, eventId, authentication.getName()));
    }

    @PostMapping("/draw")
    public ApiResponse<ExecuteDrawResponse> executeDraw(
            @PathVariable Long tournamentId,
            @Valid @RequestBody ExecuteDrawRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Bốc thăm & sinh trận đấu thành công",
                drawAndMatchService.executeDraw(tournamentId, request, authentication.getName()));
    }

    @GetMapping("/draw/history")
    public ApiResponse<List<DrawHistoryResponse>> getDrawHistory(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            Authentication authentication) {
        return ApiResponse.ok(drawAndMatchService.getDrawHistory(
                tournamentId, eventId, authentication.getName()));
    }

    @GetMapping("/matches")
    public ApiResponse<List<MatchDto>> listMatches(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) Long stageId,
            Authentication authentication) {
        return ApiResponse.ok(drawAndMatchService.listMatches(
                tournamentId, eventId, stageId, authentication.getName()));
    }
}
