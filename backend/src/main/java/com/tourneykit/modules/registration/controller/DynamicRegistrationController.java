package com.tourneykit.modules.registration.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.PublicRegistrationSchemaResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.RegistrationDetailResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.RegistrationEntryDetailResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.ReviewEntryRequest;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.SubmitRegistrationRequest;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.service.DynamicRegistrationService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DynamicRegistrationController {

    private final DynamicRegistrationService dynamicRegistrationService;

    @GetMapping("/public/tournaments/{inviteCode}/registration-schema")
    public ApiResponse<PublicRegistrationSchemaResponse> getPublicSchema(@PathVariable String inviteCode) {
        return ApiResponse.ok(dynamicRegistrationService.getPublicRegistrationSchema(inviteCode));
    }

    @PostMapping("/tournaments/invite/{inviteCode}/registrations")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RegistrationDetailResponse> submitRegistration(
            @PathVariable String inviteCode,
            @Valid @RequestBody SubmitRegistrationRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Gửi hồ sơ đăng ký thành công",
                dynamicRegistrationService.submitRegistration(inviteCode, request, authentication.getName()));
    }

    @GetMapping("/registrations/mine")
    public ApiResponse<List<RegistrationDetailResponse>> myRegistrations(Authentication authentication) {
        return ApiResponse.ok(dynamicRegistrationService.listMyRegistrations(authentication.getName()));
    }

    @PostMapping("/registrations/{registrationId}/entries/{entryId}/withdraw")
    public ApiResponse<RegistrationEntryDetailResponse> withdrawMyEntry(
            @PathVariable Long registrationId,
            @PathVariable Long entryId,
            Authentication authentication) {
        return ApiResponse.ok("Đã rút nội dung đăng ký",
                dynamicRegistrationService.withdrawMyEntry(registrationId, entryId, authentication.getName()));
    }

    @GetMapping("/tournaments/{tournamentId}/registrations")
    public ApiResponse<List<RegistrationEntryDetailResponse>> listEntriesForOrganizer(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) RegistrationEntryStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            Authentication authentication) {
        return ApiResponse.ok(dynamicRegistrationService.listEntriesForOrganizer(
                tournamentId, eventId, status, from, to, authentication.getName()));
    }

    @GetMapping("/tournaments/{tournamentId}/registrations/{registrationId}")
    public ApiResponse<RegistrationDetailResponse> getRegistrationDetail(
            @PathVariable Long tournamentId,
            @PathVariable Long registrationId,
            Authentication authentication) {
        return ApiResponse.ok(dynamicRegistrationService.getRegistrationDetail(
                tournamentId, registrationId, authentication.getName()));
    }

    @PatchMapping("/tournaments/{tournamentId}/registration-entries/{entryId}/review")
    public ApiResponse<RegistrationEntryDetailResponse> reviewEntry(
            @PathVariable Long tournamentId,
            @PathVariable Long entryId,
            @Valid @RequestBody ReviewEntryRequest request,
            Authentication authentication) {
        return ApiResponse.ok("Đã cập nhật trạng thái xét duyệt",
                dynamicRegistrationService.reviewEntry(tournamentId, entryId, request, authentication.getName()));
    }
}
