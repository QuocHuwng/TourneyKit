package com.tourneykit.modules.auth.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.infrastructure.audit.AuditLog;
import com.tourneykit.modules.ai.entity.AiUsage;
import com.tourneykit.modules.auth.dto.AdminDtos;
import com.tourneykit.modules.auth.service.AdminService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/overview")
    public ApiResponse<AdminDtos.AdminOverviewResponse> overview() {
        return ApiResponse.ok(adminService.getOverview());
    }

    @GetMapping("/users")
    public ApiResponse<List<AdminDtos.AdminUserItem>> listUsers() {
        return ApiResponse.ok(adminService.listUsers());
    }

    @PatchMapping("/users/{userId}/status")
    public ApiResponse<AdminDtos.AdminUserItem> updateUserStatus(
            @PathVariable Long userId,
            @RequestBody AdminDtos.UpdateUserStatusRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật trạng thái tài khoản",
                adminService.updateUserStatus(userId, request.active(), authentication.getName()));
    }

    @GetMapping("/tournaments")
    public ApiResponse<List<AdminDtos.AdminTournamentItem>> listTournaments() {
        return ApiResponse.ok(adminService.listTournaments());
    }

    @PatchMapping("/tournaments/{tournamentId}/visibility")
    public ApiResponse<AdminDtos.AdminTournamentItem> updateTournamentVisibility(
            @PathVariable Long tournamentId,
            @RequestBody AdminDtos.UpdateTournamentVisibilityRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật chế độ hiển thị giải",
                adminService.updateTournamentVisibility(tournamentId, request.visibility(), authentication.getName()));
    }

    @GetMapping("/ai-usage")
    public ApiResponse<List<AiUsage>> listAiUsage() {
        return ApiResponse.ok(adminService.listAiUsage());
    }

    @GetMapping("/audit-logs")
    public ApiResponse<List<AuditLog>> listAuditLogs() {
        return ApiResponse.ok(adminService.listAuditLogs());
    }
}
