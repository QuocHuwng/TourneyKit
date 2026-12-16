package com.tourneykit.modules.schedule.solver;

import java.util.List;

public record ScheduleResult(
        boolean fullyScheduled,
        List<ScheduledSlot> scheduled,
        List<UnscheduledConflict> unscheduled,
        long elapsedMs
) {}
