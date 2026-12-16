package com.tourneykit.modules.schedule.service;

import com.tourneykit.modules.schedule.solver.ConstraintScheduleSolver;
import com.tourneykit.modules.schedule.solver.ScheduleConfig;
import com.tourneykit.modules.schedule.solver.ScheduledSlot;
import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Shared 5-hard-constraint validator used by BOTH Auto Schedule and Manual Schedule
 * to guarantee identical constraint enforcement across both flows:
 * 1. No venue overlap in the same time window.
 * 2. No team playing two overlapping matches simultaneously.
 * 3. Minimum rest time between matches of the same team.
 * 4. Maximum matches per team per day.
 * 5. Match strictly within allowed daily time window.
 */
@Component
@RequiredArgsConstructor
public class ScheduleConstraintValidator {

    private final ConstraintScheduleSolver solver;

    public Optional<String> validate(
            ScheduledSlot proposed,
            List<ScheduledSlot> existingSlots,
            ScheduleConfig config,
            Map<Long, String> teamNames,
            Map<Long, String> venueNames) {
        if (proposed == null || config == null) {
            return Optional.of("INVALID_REQUEST: Thiếu thông tin lịch hoặc cấu hình giải đấu");
        }
        if (proposed.date() == null || proposed.startTime() == null || proposed.endTime() == null) {
            return Optional.of("INVALID_TIME: Thiếu ngày hoặc khung giờ thi đấu");
        }
        if (!proposed.startTime().isBefore(proposed.endTime())) {
            return Optional.of("INVALID_TIME: Giờ kết thúc (" + proposed.endTime()
                    + ") phải sau giờ bắt đầu (" + proposed.startTime() + ")");
        }

        // Delegate to ConstraintScheduleSolver's canonical 5-constraint check first
        Optional<String> solverError = solver.validateManualAssignment(proposed, existingSlots, config);
        if (solverError.isEmpty()) {
            return Optional.empty();
        }

        // Enrich the exact conflict message with readable team & venue names while preserving error codes
        return Optional.of(buildDetailedMessage(proposed, existingSlots, config, teamNames, venueNames, solverError.get()));
    }

    private String buildDetailedMessage(
            ScheduledSlot proposed,
            List<ScheduledSlot> existingSlots,
            ScheduleConfig config,
            Map<Long, String> teamNames,
            Map<Long, String> venueNames,
            String fallbackReason) {
        if (proposed.startTime().isBefore(config.windowStart())
                || proposed.endTime().isAfter(config.windowEnd())) {
            return "OUT_OF_TIME_WINDOW: Khung giờ " + proposed.startTime() + " - " + proposed.endTime()
                    + " nằm ngoài khung giờ thi đấu cho phép ("
                    + config.windowStart() + " - " + config.windowEnd() + ").";
        }

        int countA = 0;
        int countB = 0;
        for (ScheduledSlot s : existingSlots) {
            if (s.matchCode() != null && s.matchCode().equals(proposed.matchCode())) {
                continue;
            }
            if (!proposed.date().equals(s.date())) {
                continue;
            }
            if (s.venueId() != null && s.venueId().equals(proposed.venueId())
                    && intervalsOverlap(s.startTime(), s.endTime(), proposed.startTime(), proposed.endTime())) {
                String vName = venueName(venueNames, proposed.venueId());
                return "VENUE_CONFLICT: " + vName + " đã có trận " + s.matchCode()
                        + " (" + s.startTime() + " - " + s.endTime() + ") trùng khung giờ.";
            }

            if (involvesTeam(s, proposed.teamAId())) {
                countA++;
                Optional<String> teamErr = checkTeamTiming(proposed.teamAId(), s, proposed, config, teamNames);
                if (teamErr.isPresent()) {
                    return teamErr.get();
                }
            }
            if (involvesTeam(s, proposed.teamBId())) {
                countB++;
                Optional<String> teamErr = checkTeamTiming(proposed.teamBId(), s, proposed, config, teamNames);
                if (teamErr.isPresent()) {
                    return teamErr.get();
                }
            }
        }

        if (proposed.teamAId() != null && countA >= config.maxMatchesPerDay()) {
            return "MAX_MATCHES_PER_DAY: Đội " + teamName(teamNames, proposed.teamAId())
                    + " đã đạt tối đa " + config.maxMatchesPerDay() + " trận trong ngày " + proposed.date() + ".";
        }
        if (proposed.teamBId() != null && countB >= config.maxMatchesPerDay()) {
            return "MAX_MATCHES_PER_DAY: Đội " + teamName(teamNames, proposed.teamBId())
                    + " đã đạt tối đa " + config.maxMatchesPerDay() + " trận trong ngày " + proposed.date() + ".";
        }
        return fallbackReason;
    }

    private Optional<String> checkTeamTiming(
            Long teamId,
            ScheduledSlot existing,
            ScheduledSlot proposed,
            ScheduleConfig config,
            Map<Long, String> teamNames) {
        if (intervalsOverlap(existing.startTime(), existing.endTime(), proposed.startTime(), proposed.endTime())) {
            return Optional.of("TEAM_OVERLAP_CONFLICT: Đội " + teamName(teamNames, teamId)
                    + " bị trùng giờ thi đấu với trận " + existing.matchCode()
                    + " (" + existing.startTime() + " - " + existing.endTime() + ").");
        }
        long restMinutes = !existing.endTime().isAfter(proposed.startTime())
                ? Duration.between(existing.endTime(), proposed.startTime()).toMinutes()
                : Duration.between(proposed.endTime(), existing.startTime()).toMinutes();
        if (restMinutes < config.minRestMinutes()) {
            return Optional.of("TEAM_REST_CONFLICT: Đội " + teamName(teamNames, teamId)
                    + " chỉ nghỉ " + restMinutes + " phút so với trận " + existing.matchCode()
                    + " (yêu cầu tối thiểu " + config.minRestMinutes() + " phút).");
        }
        return Optional.empty();
    }

    private boolean involvesTeam(ScheduledSlot s, Long teamId) {
        if (teamId == null) return false;
        return teamId.equals(s.teamAId()) || teamId.equals(s.teamBId());
    }

    private boolean intervalsOverlap(LocalTime aStart, LocalTime aEnd, LocalTime bStart, LocalTime bEnd) {
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    private String teamName(Map<Long, String> teamNames, Long teamId) {
        if (teamNames != null && teamNames.containsKey(teamId)) {
            return teamNames.get(teamId);
        }
        return "#" + teamId;
    }

    private String venueName(Map<Long, String> venueNames, Long venueId) {
        if (venueNames != null && venueNames.containsKey(venueId)) {
            return venueNames.get(venueId);
        }
        return "Sân #" + venueId;
    }
}
