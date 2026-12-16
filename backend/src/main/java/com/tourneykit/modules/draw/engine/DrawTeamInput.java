package com.tourneykit.modules.draw.engine;

public record DrawTeamInput(
        Long teamId,
        String teamName,
        Integer seedNumber
) {}
