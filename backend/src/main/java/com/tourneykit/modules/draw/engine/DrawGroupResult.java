package com.tourneykit.modules.draw.engine;

import java.util.List;

public record DrawGroupResult(
        String groupName,
        List<DrawTeamInput> teams
) {}
