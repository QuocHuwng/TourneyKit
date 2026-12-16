package com.tourneykit.modules.match.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchResultRequest;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchResultResponse;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchWithResultDto;
import com.tourneykit.modules.match.service.MatchResultService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}")
@RequiredArgsConstructor
public class MatchResultController {

    private final MatchResultService matchResultService;

    @GetMapping("/results")
    public ApiResponse<List<MatchWithResultDto>> listMatchesWithResults(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            Authentication authentication) {
        return ApiResponse.ok(matchResultService.listMatchesWithResults(
                tournamentId, eventId, authentication.getName()));
    }

    @PostMapping("/matches/{matchId}/result")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MatchResultResponse> submitResult(
            @PathVariable Long tournamentId,
            @PathVariable Long matchId,
            @Valid @RequestBody MatchResultRequest request,
            Authentication authentication) {
        return ApiResponse.ok(
                "Đã lưu kết quả nháp, vui lòng xác nhận để cập nhật nhánh đấu và bảng xếp hạng",
                matchResultService.submitResult(tournamentId, matchId, request, authentication.getName()));
    }

    @GetMapping("/matches/{matchId}/result")
    public ApiResponse<MatchResultResponse> getResult(
            @PathVariable Long tournamentId,
            @PathVariable Long matchId,
            Authentication authentication) {
        return ApiResponse.ok(matchResultService.getMatchResult(
                tournamentId, matchId, authentication.getName()));
    }

    @PutMapping("/matches/{matchId}/result")
    public ApiResponse<MatchResultResponse> updateDraftResult(
            @PathVariable Long tournamentId,
            @PathVariable Long matchId,
            @Valid @RequestBody MatchResultRequest request,
            Authentication authentication) {
        return ApiResponse.ok(
                "Đã cập nhật kết quả nháp thành công",
                matchResultService.updateDraftResult(tournamentId, matchId, request, authentication.getName()));
    }

    @PostMapping("/matches/{matchId}/result/confirm")
    public ApiResponse<MatchResultResponse> confirmResult(
            @PathVariable Long tournamentId,
            @PathVariable Long matchId,
            Authentication authentication) {
        return ApiResponse.ok(
                "Đã xác nhận kết quả chính thức thành công",
                matchResultService.confirmResult(tournamentId, matchId, authentication.getName()));
    }
}
