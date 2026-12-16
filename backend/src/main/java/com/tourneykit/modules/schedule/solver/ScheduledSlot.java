package com.tourneykit.modules.schedule.solver;

import java.time.LocalDate;
import java.time.LocalTime;

public record ScheduledSlot(
        String matchCode,
        Long teamAId,
        Long teamBId,
        Long venueId,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime
) {}
