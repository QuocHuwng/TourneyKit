package com.tourneykit.modules.schedule.solver;

public record UnscheduledConflict(
        String matchCode,
        Long teamAId,
        Long teamBId,
        String reasonCode,
        String detail
) {}
