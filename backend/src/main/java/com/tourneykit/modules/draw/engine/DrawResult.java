package com.tourneykit.modules.draw.engine;

import java.util.List;

public record DrawResult(
        String randomSeed,
        List<DrawGroupResult> groups,
        List<DrawStep> revealSteps
) {
    public record DrawStep(
            int stepNumber,
            String groupName,
            int slotIndex,
            DrawTeamInput team
    ) {}
}
