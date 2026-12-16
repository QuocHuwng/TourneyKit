package com.tourneykit.modules.match;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.modules.match.dto.MatchResultDtos.SetScoreDto;
import com.tourneykit.modules.match.service.MatchResultEvaluator;
import com.tourneykit.modules.match.service.MatchResultEvaluator.EvaluationOutcome;
import java.util.List;
import org.junit.jupiter.api.Test;

class MatchResultEvaluatorTest {

    private final MatchResultEvaluator evaluator = new MatchResultEvaluator();

    @Test
    void evaluatesNormalWinAndGroupDrawForFootball() {
        EvaluationOutcome winA = evaluator.evaluate(
                10L, 20L, 3, 1, null, null, null, "NORMAL", null, "GROUP", "FOOTBALL");
        assertThat(winA.winnerTeamId()).isEqualTo(10L);

        EvaluationOutcome draw = evaluator.evaluate(
                10L, 20L, 2, 2, null, null, null, "NORMAL", null, "GROUP", "FOOTBALL");
        assertThat(draw.winnerTeamId()).isNull();
    }

    @Test
    void rejectsDrawInKnockoutOrNoDrawSportWithoutPenalty() {
        assertThatThrownBy(() -> evaluator.evaluate(
                10L, 20L, 1, 1, null, null, null, "NORMAL", null, "KNOCKOUT", "FOOTBALL"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Knock-out");

        assertThatThrownBy(() -> evaluator.evaluate(
                10L, 20L, 1, 1, null, null, null, "NORMAL", null, "GROUP", "BADMINTON"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("BADMINTON");
    }

    @Test
    void resolvesKnockoutDrawViaPenaltyAndValidatesSetScores() {
        EvaluationOutcome penWinB = evaluator.evaluate(
                10L, 20L, 1, 1, 3, 5, null, "NORMAL", null, "KNOCKOUT", "FOOTBALL");
        assertThat(penWinB.winnerTeamId()).isEqualTo(20L);

        EvaluationOutcome badmintonSets = evaluator.evaluate(
                10L, 20L, 2, 1, null, null,
                List.of(new SetScoreDto(1, 21, 18), new SetScoreDto(2, 19, 21), new SetScoreDto(3, 21, 15)),
                "NORMAL", null, "GROUP", "BADMINTON");
        assertThat(badmintonSets.winnerTeamId()).isEqualTo(10L);

        assertThatThrownBy(() -> evaluator.evaluate(
                10L, 20L, 2, 0, null, null,
                List.of(new SetScoreDto(1, 21, 21)), "NORMAL", null, "GROUP", "BADMINTON"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("set #1");
    }

    @Test
    void handlesWalkoverAndSlotNormalization() {
        EvaluationOutcome woB = evaluator.evaluate(
                10L, 20L, 0, 3, null, null, null, "WALKOVER_B", null, "KNOCKOUT", "FOOTBALL");
        assertThat(woB.winnerTeamId()).isEqualTo(20L);

        assertThat(evaluator.normalizeNextSlot("A")).isEqualTo("TEAM_A");
        assertThat(evaluator.normalizeNextSlot("team_b")).isEqualTo("TEAM_B");
        assertThat(evaluator.normalizeNextSlot("INVALID")).isNull();
    }
}
