package com.tourneykit.modules.draw;

import com.tourneykit.modules.draw.engine.DrawGroupResult;
import com.tourneykit.modules.draw.engine.DrawResult;
import com.tourneykit.modules.draw.engine.DrawTeamInput;
import com.tourneykit.modules.draw.engine.SeededDrawEngine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SeededDrawEngineTest {

    private final SeededDrawEngine engine = new SeededDrawEngine();

    @Test
    void sameSeedProducesIdenticalDrawRegardlessOfInputOrder() {
        List<DrawTeamInput> teams = sampleTeams(8);
        List<DrawTeamInput> shuffledInput = new ArrayList<>(teams);
        Collections.reverse(shuffledInput);

        DrawResult run1 = engine.drawGroups(teams, 2, "TK-2026-SEED-01");
        DrawResult run2 = engine.drawGroups(shuffledInput, 2, "TK-2026-SEED-01");

        assertThat(run1.groups()).isEqualTo(run2.groups());
        assertThat(run1.revealSteps()).isEqualTo(run2.revealSteps());
        assertThat(run1.revealSteps()).hasSize(8);
    }

    @Test
    void topSeedsAreSeparatedEvenlyAcrossGroups() {
        List<DrawTeamInput> teams = sampleTeams(16);
        DrawResult result = engine.drawGroups(teams, 4, "TK-2026-16-TEAMS");

        assertThat(result.groups()).hasSize(4);
        for (DrawGroupResult group : result.groups()) {
            assertThat(group.teams()).hasSize(4);
            long topSeedCount = group.teams().stream()
                    .filter(t -> t.seedNumber() != null && t.seedNumber() <= 4)
                    .count();
            assertThat(topSeedCount).isEqualTo(1);
        }
    }

    @Test
    void tieBreakerDrawIsDeterministic() {
        List<DrawTeamInput> tied = List.of(
                new DrawTeamInput(5L, "The Warriors", null),
                new DrawTeamInput(6L, "Phoenix FC", null),
                new DrawTeamInput(7L, "Hanoi Bulls", null)
        );
        List<DrawTeamInput> reversed = List.of(tied.get(2), tied.get(0), tied.get(1));

        List<DrawTeamInput> order1 = engine.drawTieBreakerOrder(tied, "TB-99123");
        List<DrawTeamInput> order2 = engine.drawTieBreakerOrder(reversed, "TB-99123");

        assertThat(order1).isEqualTo(order2);
        assertThat(order1).hasSize(3);
    }

    private List<DrawTeamInput> sampleTeams(int count) {
        List<DrawTeamInput> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            Integer seed = i <= 4 ? i : null;
            list.add(new DrawTeamInput((long) i, "Đội " + i, seed));
        }
        return list;
    }
}
