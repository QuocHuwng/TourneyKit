package com.tourneykit.modules.standing;

import static org.assertj.core.api.Assertions.assertThat;

import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.standing.dto.StandingsDtos.RankingRuleDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.StandingRowDto;
import com.tourneykit.modules.standing.service.StandingsCalculator;
import com.tourneykit.modules.team.entity.Team;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StandingsCalculatorTest {

    private final StandingsCalculator calculator = new StandingsCalculator();

    @Test
    void calculatesPointsGoalDiffAndIgnoresDraftOrByeMatches() {
        Team t1 = Team.builder().id(1L).name("Alpha").build();
        Team t2 = Team.builder().id(2L).name("Beta").build();
        Team t3 = Team.builder().id(3L).name("Gamma").build();

        Match m1 = Match.builder().id(101L).teamAId(1L).teamBId(2L).status("COMPLETED").bye(false).build();
        Match m2 = Match.builder().id(102L).teamAId(2L).teamBId(3L).status("COMPLETED").bye(false).build();
        // Draft result -> MUST NOT be counted!
        Match m3 = Match.builder().id(103L).teamAId(1L).teamBId(3L).status("SCHEDULED").bye(false).build();
        // BYE match -> MUST NOT be counted!
        Match m4 = Match.builder().id(104L).teamAId(3L).teamBId(null).status("BYE").bye(true).build();

        MatchResult r1 = MatchResult.builder()
                .matchId(101L).scoreA(3).scoreB(0).winnerTeamId(1L).resultStatus("CONFIRMED").build();
        MatchResult r2 = MatchResult.builder()
                .matchId(102L).scoreA(1).scoreB(1).winnerTeamId(null).resultStatus("CONFIRMED").build();
        MatchResult r3Draft = MatchResult.builder()
                .matchId(103L).scoreA(0).scoreB(5).winnerTeamId(3L).resultStatus("DRAFT").build();

        RankingRuleDto rule = new RankingRuleDto(3, 1, 0, List.of("POINTS", "GOAL_DIFF", "GOALS_FOR", "HEAD_TO_HEAD"));
        List<StandingRowDto> rows = calculator.calculate(
                List.of(t1, t2, t3),
                List.of(m1, m2, m3, m4),
                Map.of(101L, r1, 102L, r2, 103L, r3Draft),
                rule
        );

        assertThat(rows).hasSize(3);
        // #1 Alpha: 3 pts, GD +3
        assertThat(rows.get(0).teamName()).isEqualTo("Alpha");
        assertThat(rows.get(0).points()).isEqualTo(3);
        assertThat(rows.get(0).played()).isEqualTo(1);
        assertThat(rows.get(0).goalDiff()).isEqualTo(3);

        // #2 Gamma: 1 pt, GD 0 (ahead of Beta who has 1 pt, GD -3)
        assertThat(rows.get(1).teamName()).isEqualTo("Gamma");
        assertThat(rows.get(1).points()).isEqualTo(1);
        assertThat(rows.get(1).goalDiff()).isEqualTo(0);

        // #3 Beta: 1 pt, GD -3
        assertThat(rows.get(2).teamName()).isEqualTo("Beta");
        assertThat(rows.get(2).points()).isEqualTo(1);
        assertThat(rows.get(2).goalDiff()).isEqualTo(-3);
    }

    @Test
    void respectsCustomTieBreakerOrderHeadToHeadBeforeGoalDiff() {
        Team t1 = Team.builder().id(1L).name("Alpha").build();
        Team t2 = Team.builder().id(2L).name("Beta").build();
        Team t3 = Team.builder().id(3L).name("Gamma").build();

        // Alpha beats Beta 1-0; Beta beats Gamma 5-0; Gamma beats Alpha 1-0? No, let's give Alpha & Beta same 3 pts:
        // Alpha beats Beta 1-0 (Alpha 3 pts, GD +1), Beta beats Gamma 4-0 (Beta 3 pts, GD +3), Alpha loses to Gamma 0-1 (Alpha 3 pts, GD 0)
        // Wait: if Gamma beats Alpha 1-0, all 3 have 3 pts. Instead: Beta beats Gamma 5-0, Alpha beats Beta 1-0, Alpha & Beta both have 3 pts;
        // Beta has GD +4, Alpha has GD +1, BUT Alpha beat Beta head-to-head!
        Match m1 = Match.builder().id(201L).teamAId(1L).teamBId(2L).status("COMPLETED").bye(false).build();
        Match m2 = Match.builder().id(202L).teamAId(2L).teamBId(3L).status("COMPLETED").bye(false).build();

        MatchResult r1 = MatchResult.builder()
                .matchId(201L).scoreA(1).scoreB(0).winnerTeamId(1L).resultStatus("CONFIRMED").build();
        MatchResult r2 = MatchResult.builder()
                .matchId(202L).scoreA(5).scoreB(0).winnerTeamId(2L).resultStatus("CONFIRMED").build();

        // With HEAD_TO_HEAD before GOAL_DIFF -> Alpha ranks #1 ahead of Beta!
        RankingRuleDto h2hFirst = new RankingRuleDto(3, 1, 0, List.of("POINTS", "HEAD_TO_HEAD", "GOAL_DIFF"));
        List<StandingRowDto> rowsH2H = calculator.calculate(
                List.of(t1, t2, t3), List.of(m1, m2), Map.of(201L, r1, 202L, r2), h2hFirst);
        assertThat(rowsH2H.get(0).teamName()).isEqualTo("Alpha");
        assertThat(rowsH2H.get(1).teamName()).isEqualTo("Beta");

        // With GOAL_DIFF before HEAD_TO_HEAD -> Beta (+4) ranks #1 ahead of Alpha (+1)!
        RankingRuleDto gdFirst = new RankingRuleDto(3, 1, 0, List.of("POINTS", "GOAL_DIFF", "HEAD_TO_HEAD"));
        List<StandingRowDto> rowsGD = calculator.calculate(
                List.of(t1, t2, t3), List.of(m1, m2), Map.of(201L, r1, 202L, r2), gdFirst);
        assertThat(rowsGD.get(0).teamName()).isEqualTo("Beta");
        assertThat(rowsGD.get(1).teamName()).isEqualTo("Alpha");
    }
}
