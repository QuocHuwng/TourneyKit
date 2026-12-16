package com.tourneykit.modules.tournament.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.infrastructure.audit.AuditLog;
import com.tourneykit.modules.tournament.dto.CreateTournamentRequest;
import com.tourneykit.modules.tournament.dto.TournamentResponse;
import com.tourneykit.modules.tournament.dto.UpdateTournamentSettingsRequest;
import com.tourneykit.modules.tournament.service.TournamentService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments")
@RequiredArgsConstructor
public class TournamentController {

    private final TournamentService tournamentService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TournamentResponse> create(
            @Valid @RequestBody CreateTournamentRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Tạo giải đấu thành công",
                tournamentService.createTournament(request, authentication.getName()));
    }

    @GetMapping("/mine")
    public ApiResponse<List<TournamentResponse>> mine(Authentication authentication) {
        return ApiResponse.ok(tournamentService.listMyTournaments(authentication.getName()));
    }

    @GetMapping("/{id}")
    public ApiResponse<TournamentResponse> getForOrganizer(
            @PathVariable Long id,
            Authentication authentication) {
        return ApiResponse.ok(tournamentService.getForOrganizer(id, authentication.getName()));
    }

    @PatchMapping("/{id}/settings")
    public ApiResponse<TournamentResponse> updateSettings(
            @PathVariable Long id,
            @RequestBody UpdateTournamentSettingsRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật cài đặt giải",
                tournamentService.updateSettings(id, request, authentication.getName()));
    }

    @GetMapping("/{id}/audit-logs")
    public ApiResponse<List<AuditLog>> auditLogs(
            @PathVariable Long id,
            Authentication authentication) {
        return ApiResponse.ok(tournamentService.getAuditLogs(id, authentication.getName()));
    }
}
