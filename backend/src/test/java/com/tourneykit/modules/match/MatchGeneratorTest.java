package com.tourneykit.modules.match;

import com.tourneykit.modules.draw.engine.DrawResult;
import com.tourneykit.modules.draw.engine.DrawTeamInput;
import com.tourneykit.modules.draw.engine.SeededDrawEngine;
import com.tourneykit.modules.match.generator.GeneratedMatch;
import com.tourneykit.modules.match.generator.MatchGenerator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class MatchGeneratorTest {

    private final MatchGenerator generator = new MatchGenerator();
    private final SeededDrawEngine drawEngine = new SeededDrawEngine();

    @ParameterizedTest
    @ValueSource(ints = {4, 5, 6, 8, 12, 16})
    void roundRobinGeneratesExactUniquePairsAndValidRounds(int teamCount) {
        List<DrawTeamInput> teams = createTeams(teamCount);
        List<GeneratedMatch> matches = generator.generateRoundRobin(teams, null, "RR-");

        int expectedMatches = teamCount * (teamCount - 1) / 2;
        assertThat(matches).hasSize(expectedMatches);

        Set<String> seenPairs = new HashSet<>();
        Map<Integer, Set<Long>> teamsPerRound = new HashMap<>();

        for (GeneratedMatch m : matches) {
            long minId = Math.min(m.teamAId(), m.teamBId());
            long maxId = Math.max(m.teamAId(), m.teamBId());
            assertThat(seenPairs.add(minId + "-" + maxId))
                    .as("Cặp đấu không được lặp lại")
                    .isTrue();

            Set<Long> roundTeams = teamsPerRound.computeIfAbsent(m.roundNumber(), k -> new HashSet<>());
            assertThat(roundTeams.add(m.teamAId())).isTrue();
            assertThat(roundTeams.add(m.teamBId())).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {4, 5, 6, 8, 10, 16})
    void knockoutHandlesByesAndLinksAllRoundsToFinal(int teamCount) {
        List<DrawTeamInput> teams = createTeams(teamCount);
        List<GeneratedMatch> matches = generator.generateKnockout(teams, "KO-");

        int bracketSize = 1;
        while (bracketSize < teamCount) bracketSize <<= 1;

        assertThat(matches).hasSize(bracketSize - 1);
        long byeCount = matches.stream().filter(GeneratedMatch::isBye).count();
        assertThat(byeCount).isEqualTo(bracketSize - teamCount);

        long finals = matches.stream().filter(m -> m.nextMatchCode() == null).count();
        assertThat(finals).isEqualTo(1);
        assertThat(matches.get(matches.size() - 1).roundName()).isEqualTo("Chung kết");
    }

    @Test
    void groupAndKnockout16TeamsGeneratesGroupAndEliminationStages() {
        List<DrawTeamInput> teams = createTeams(16);
        DrawResult draw = drawEngine.drawGroups(teams, 4, "GK-16-SEED");
        List<GeneratedMatch> all = generator.generateGroupAndKnockout(draw.groups(), 2);

        // 4 groups * (4*3/2 = 6 matches) = 24 group matches + 7 knockout matches (8 qualifiers) = 31
        long groupMatches = all.stream().filter(m -> "GROUP".equals(m.stageType())).count();
        long knockoutMatches = all.stream().filter(m -> "KNOCKOUT".equals(m.stageType())).count();

        assertThat(groupMatches).isEqualTo(24);
        assertThat(knockoutMatches).isEqualTo(7);
        assertThat(all).hasSize(31);
    }

    private List<DrawTeamInput> createTeams(int count) {
        List<DrawTeamInput> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            list.add(new DrawTeamInput((long) i, "Đội " + i, i <= 4 ? i : null));
        }
        return list;
    }
}
