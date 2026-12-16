package com.tourneykit.modules.tournament.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.tournament.dto.TournamentResponse;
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
}
