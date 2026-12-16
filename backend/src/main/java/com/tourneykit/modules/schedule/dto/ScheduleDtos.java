package com.tourneykit.modules.schedule.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class ScheduleDtos {

    private ScheduleDtos() {}

    public record AutoScheduleRequest(
            Long eventId,
            LocalDate startDate,
            LocalDate endDate,
            Boolean overwriteScheduled
    ) {}

    public record ManualScheduleRequest(
            @NotNull(message = "Vui lòng chọn sân thi đấu")
            Long venueId,
            @NotNull(message = "Vui lòng chọn ngày thi đấu")
            LocalDate scheduledDate,
            @NotNull(message = "Vui lòng chọn giờ bắt đầu")
            LocalTime scheduledStartTime,
            LocalTime scheduledEndTime
    ) {}

    public record VenueSummaryDto(
            Long id,
            String name,
            String locationNote,
            boolean active
    ) {}

    public record ScheduledMatchDto(
            Long matchId,
            String matchCode,
            Long eventId,
            String eventName,
            Long stageId,
            String stageType,
            String stageName,
            Long groupId,
            String groupName,
            int roundNumber,
            int matchOrder,
            Long teamAId,
            String teamAName,
            Long teamBId,
            String teamBName,
            Long venueId,
            String venueName,
            LocalDate scheduledDate,
            LocalTime scheduledStartTime,
            LocalTime scheduledEndTime,
            String status,
            boolean bye
    ) {}

    public record ScheduleConflictDto(
            Long matchId,
            String matchCode,
            Long teamAId,
            String teamAName,
            Long teamBId,
            String teamBName,
            String reasonCode,
            String detail
    ) {}

    public record AutoScheduleResponse(
            Long tournamentId,
            Long eventId,
            boolean fullyScheduled,
            int totalTargetMatches,
            int scheduledCount,
            int unscheduledCount,
            int preservedCompletedCount,
            long elapsedMs,
            List<ScheduledMatchDto> matches,
            List<ScheduleConflictDto> conflicts
    ) {}

    public record TournamentScheduleResponse(
            Long tournamentId,
            Long eventId,
            LocalDate filterDate,
            List<VenueSummaryDto> venues,
            List<LocalDate> dates,
            LocalTime timeWindowStart,
            LocalTime timeWindowEnd,
            int matchDurationMinutes,
            int minRestMinutes,
            int maxMatchesPerDay,
            int totalMatches,
            int scheduledCount,
            int unscheduledCount,
            int completedCount,
            List<ScheduledMatchDto> scheduledMatches,
            List<ScheduledMatchDto> unscheduledMatches
    ) {}
}
