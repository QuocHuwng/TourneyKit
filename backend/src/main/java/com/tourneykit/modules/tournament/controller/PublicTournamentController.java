package com.tourneykit.modules.tournament.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchWithResultDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.TournamentStandingsResponse;
import com.tourneykit.modules.tournament.dto.TournamentResponse;
import com.tourneykit.modules.tournament.service.PublicTournamentViewService;
import com.tourneykit.modules.tournament.service.PublicTournamentViewService.PublicEventSummaryDto;
import com.tourneykit.modules.tournament.service.PublicTournamentViewService.PublicTeamSummaryDto;
import com.tourneykit.modules.tournament.service.TournamentService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/tournaments")
@RequiredArgsConstructor
public class PublicTournamentController {

    private final TournamentService tournamentService;
    private final PublicTournamentViewService publicTournamentViewService;

    @GetMapping
    public ApiResponse<List<TournamentResponse>> listPublic(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sport) {
        return ApiResponse.ok(tournamentService.listPublicTournaments(q, status, sport));
    }

    @GetMapping("/{code}")
    public ApiResponse<TournamentResponse> getByCode(@PathVariable String code) {
        return ApiResponse.ok(tournamentService.getPublicByCode(code));
    }

    @GetMapping("/{code}/events")
    public ApiResponse<List<PublicEventSummaryDto>> listPublicEvents(@PathVariable String code) {
        return ApiResponse.ok(publicTournamentViewService.listPublicEvents(code));
    }

    @GetMapping("/{code}/matches")
    public ApiResponse<List<MatchWithResultDto>> listPublicMatches(
            @PathVariable String code,
            @RequestParam(required = false) Long eventId) {
        return ApiResponse.ok(publicTournamentViewService.listPublicMatches(code, eventId));
    }

    @GetMapping("/{code}/standings")
    public ApiResponse<TournamentStandingsResponse> getPublicStandings(
            @PathVariable String code,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) Long groupId) {
        return ApiResponse.ok(publicTournamentViewService.getPublicStandings(code, eventId, groupId));
    }

    @GetMapping("/{code}/teams")
    public ApiResponse<List<PublicTeamSummaryDto>> listPublicTeams(
            @PathVariable String code,
            @RequestParam(required = false) Long eventId) {
        return ApiResponse.ok(publicTournamentViewService.listPublicApprovedTeams(code, eventId));
    }
}
