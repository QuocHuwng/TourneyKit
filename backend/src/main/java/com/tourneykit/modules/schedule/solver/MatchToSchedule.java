package com.tourneykit.modules.schedule.solver;

public record MatchToSchedule(
        String matchCode,
        int roundNumber,
        Long teamAId,
        Long teamBId
) {}
