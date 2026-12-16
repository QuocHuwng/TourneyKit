package com.tourneykit.modules.schedule.solver;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record ScheduleConfig(
        List<LocalDate> dates,
        List<Long> venueIds,
        LocalTime windowStart,
        LocalTime windowEnd,
        int matchDurationMinutes,
        int minRestMinutes,
        int maxMatchesPerDay
) {}
