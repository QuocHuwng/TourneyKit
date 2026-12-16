package com.tourneykit.modules.standing.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.standing.dto.StandingsDtos.TournamentStandingsResponse;
import com.tourneykit.modules.standing.service.StandingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}")
@RequiredArgsConstructor
public class StandingsController {

    private final StandingsService standingsService;

    @GetMapping("/standings")
    public ApiResponse<TournamentStandingsResponse> getStandings(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) Long groupId,
            Authentication authentication) {
        return ApiResponse.ok(standingsService.getStandings(
                tournamentId, eventId, groupId, authentication.getName()));
    }
}
