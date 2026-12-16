package com.tourneykit.modules.schedule.controller;

import com.tourneykit.common.response.ApiResponse;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.AutoScheduleRequest;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.AutoScheduleResponse;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.ManualScheduleRequest;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.ScheduledMatchDto;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.TournamentScheduleResponse;
import com.tourneykit.modules.schedule.service.ScheduleService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tournaments/{tournamentId}")
@RequiredArgsConstructor
public class ScheduleController {

    private final ScheduleService scheduleService;

    @PostMapping("/schedule/auto")
    public ApiResponse<AutoScheduleResponse> autoSchedule(
            @PathVariable Long tournamentId,
            @RequestBody(required = false) AutoScheduleRequest request,
            Authentication authentication) {
        AutoScheduleResponse response = scheduleService.autoSchedule(
                tournamentId,
                request != null ? request : new AutoScheduleRequest(null, null, null, false),
                authentication.getName());
        String msg = response.fullyScheduled()
                ? "Tự động xếp lịch thành công (" + response.scheduledCount() + " trận)"
                : "Đã xếp " + response.scheduledCount() + "/" + response.totalTargetMatches()
                        + " trận (" + response.unscheduledCount() + " trận còn xung đột)";
        return ApiResponse.ok(msg, response);
    }

    @GetMapping("/schedule")
    public ApiResponse<TournamentScheduleResponse> getSchedule(
            @PathVariable Long tournamentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long eventId,
            Authentication authentication) {
        return ApiResponse.ok(scheduleService.getSchedule(
                tournamentId, date, eventId, authentication.getName()));
    }

    @PatchMapping("/matches/{matchId}/schedule")
    public ApiResponse<ScheduledMatchDto> manualUpdateSchedule(
            @PathVariable Long tournamentId,
            @PathVariable Long matchId,
            @Valid @RequestBody ManualScheduleRequest request,
            Authentication authentication) {
        return ApiResponse.ok(
                "Cập nhật lịch thi đấu thành công",
                scheduleService.manualUpdateSchedule(tournamentId, matchId, request, authentication.getName()));
    }
}
