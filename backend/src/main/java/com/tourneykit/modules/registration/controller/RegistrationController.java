package com.tourneykit.modules.registration.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.registration.dto.RegisterTeamRequest;
import com.tourneykit.modules.registration.dto.TeamResponse;
import com.tourneykit.modules.registration.service.RegistrationService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class RegistrationController {

    private final RegistrationService registrationService;

    @PostMapping("/registrations/invite/{inviteCode}")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TeamResponse> registerByInvite(
            @PathVariable String inviteCode,
            @Valid @RequestBody RegisterTeamRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã gửi hồ sơ đăng ký đội",
                registrationService.registerByInviteCode(inviteCode, request, authentication.getName()));
    }

    @GetMapping("/tournaments/{tournamentId}/teams")
    public ApiResponse<List<TeamResponse>> listTeams(
            @PathVariable Long tournamentId,
            Authentication authentication) {
        return ApiResponse.ok(registrationService.listTeamsForOrganizer(tournamentId, authentication.getName()));
    }

    @PostMapping("/tournaments/{tournamentId}/teams/{teamId}/approve")
    public ApiResponse<TeamResponse> approveTeam(
            @PathVariable Long tournamentId,
            @PathVariable Long teamId,
            Authentication authentication) {
        return ApiResponse.ok("Đã duyệt đội",
                registrationService.approveTeam(tournamentId, teamId, authentication.getName()));
    }

    @PostMapping("/tournaments/{tournamentId}/teams/{teamId}/reject")
    public ApiResponse<TeamResponse> rejectTeam(
            @PathVariable Long tournamentId,
            @PathVariable Long teamId,
            Authentication authentication) {
        return ApiResponse.ok("Đã từ chối đội",
                registrationService.rejectTeam(tournamentId, teamId, authentication.getName()));
    }

    @GetMapping("/teams/mine")
    public ApiResponse<List<TeamResponse>> myTeams(Authentication authentication) {
        return ApiResponse.ok(registrationService.listMyTeams(authentication.getName()));
    }

    @PostMapping("/teams/{teamId}/players")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TeamResponse> addPlayer(
            @PathVariable Long teamId,
            @Valid @RequestBody RegisterTeamRequest.PlayerInput playerInput,
            Authentication authentication) {
        return ApiResponse.ok("Đã thêm thành viên",
                registrationService.addPlayer(teamId, playerInput, authentication.getName()));
    }
}
