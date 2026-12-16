package com.tourneykit.modules.match.generator;

public record GeneratedMatch(
        String matchCode,
        String stageType,
        String groupName,
        String roundName,
        int roundNumber,
        int matchOrder,
        Long teamAId,
        String teamALabel,
        Long teamBId,
        String teamBLabel,
        boolean isBye,
        String nextMatchCode,
        String nextMatchSlot
) {}
