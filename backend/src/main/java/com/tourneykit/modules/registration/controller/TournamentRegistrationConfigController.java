package com.tourneykit.modules.registration.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.CreateTournamentFieldRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.ReorderFieldsRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.ToggleFieldRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentEventResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentFieldResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentRegistrationConfigResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.UpdateTournamentFieldRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.UpdateTournamentSportConfigRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.UpsertTournamentEventRequest;
import com.tourneykit.modules.registration.service.TournamentConfigCloneService.CloneSummary;
import com.tourneykit.modules.registration.service.TournamentRegistrationConfigService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}/registration-config")
@RequiredArgsConstructor
public class TournamentRegistrationConfigController {

    private final TournamentRegistrationConfigService configService;

    @GetMapping
    public ApiResponse<TournamentRegistrationConfigResponse> getConfig(
            @PathVariable Long tournamentId,
            Authentication authentication) {
        return ApiResponse.ok(configService.getConfig(tournamentId, authentication.getName()));
    }

    @PutMapping("/sport")
    public ApiResponse<TournamentRegistrationConfigResponse> updateSportConfig(
            @PathVariable Long tournamentId,
            @Valid @RequestBody UpdateTournamentSportConfigRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật cấu hình môn thể thao",
                configService.updateSportConfig(tournamentId, request, authentication.getName()));
    }

    @PostMapping("/auto-clone")
    public ApiResponse<CloneSummary> triggerAutoClone(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            Authentication authentication) {
        return ApiResponse.ok("Đã đồng bộ cấu hình mẫu",
                configService.triggerAutoClone(tournamentId, eventId, authentication.getName()));
    }

    @PostMapping("/events")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TournamentEventResponse> createEvent(
            @PathVariable Long tournamentId,
            @Valid @RequestBody UpsertTournamentEventRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã thêm nội dung thi đấu",
                configService.createEvent(tournamentId, request, authentication.getName()));
    }

    @PutMapping("/events/{eventId}")
    public ApiResponse<TournamentEventResponse> updateEvent(
            @PathVariable Long tournamentId,
            @PathVariable Long eventId,
            @Valid @RequestBody UpsertTournamentEventRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật nội dung thi đấu",
                configService.updateEvent(tournamentId, eventId, request, authentication.getName()));
    }

    @PostMapping("/fields")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<TournamentFieldResponse> createField(
            @PathVariable Long tournamentId,
            @Valid @RequestBody CreateTournamentFieldRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã thêm trường đăng ký",
                configService.createField(tournamentId, request, authentication.getName()));
    }

    @PutMapping("/fields/{fieldId}")
    public ApiResponse<TournamentFieldResponse> updateField(
            @PathVariable Long tournamentId,
            @PathVariable Long fieldId,
            @Valid @RequestBody UpdateTournamentFieldRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật trường đăng ký",
                configService.updateField(tournamentId, fieldId, request, authentication.getName()));
    }

    @PatchMapping("/fields/{fieldId}/toggle")
    public ApiResponse<TournamentFieldResponse> toggleField(
            @PathVariable Long tournamentId,
            @PathVariable Long fieldId,
            @Valid @RequestBody ToggleFieldRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật trạng thái trường đăng ký",
                configService.toggleField(tournamentId, fieldId, request.enabled(), authentication.getName()));
    }

    @PatchMapping("/fields/reorder")
    public ApiResponse<List<TournamentFieldResponse>> reorderFields(
            @PathVariable Long tournamentId,
            @Valid @RequestBody ReorderFieldsRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật thứ tự trường đăng ký",
                configService.reorderFields(tournamentId, request, authentication.getName()));
    }

    @DeleteMapping("/fields/{fieldId}")
    public ApiResponse<Void> deleteOrArchiveField(
            @PathVariable Long tournamentId,
            @PathVariable Long fieldId,
            Authentication authentication) {
        configService.deleteOrArchiveField(tournamentId, fieldId, authentication.getName());
        return ApiResponse.ok("Đã xóa/lưu trữ trường đăng ký", null);
    }
}
