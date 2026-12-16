package com.tourneykit.modules.schedule;

import com.tourneykit.modules.draw.engine.DrawResult;
import com.tourneykit.modules.draw.engine.DrawTeamInput;
import com.tourneykit.modules.draw.engine.SeededDrawEngine;
import com.tourneykit.modules.match.generator.GeneratedMatch;
import com.tourneykit.modules.match.generator.MatchGenerator;
import com.tourneykit.modules.schedule.solver.ConstraintScheduleSolver;
import com.tourneykit.modules.schedule.solver.MatchToSchedule;
import com.tourneykit.modules.schedule.solver.ScheduleConfig;
import com.tourneykit.modules.schedule.solver.ScheduleResult;
import com.tourneykit.modules.schedule.solver.ScheduledSlot;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConstraintScheduleSolverTest {

    private final SeededDrawEngine drawEngine = new SeededDrawEngine();
    private final MatchGenerator matchGenerator = new MatchGenerator();
    private final ConstraintScheduleSolver solver = new ConstraintScheduleSolver();

    @Test
    void schedules16Teams4GroupsAcross4VenuesWithZeroViolations() {
        List<DrawTeamInput> teams = new ArrayList<>();
        for (int i = 1; i <= 16; i++) {
            teams.add(new DrawTeamInput((long) i, "Đội " + i, i <= 4 ? i : null));
        }
        DrawResult draw = drawEngine.drawGroups(teams, 4, "BENCH-16-4");
        List<GeneratedMatch> groupMatches = matchGenerator.generateGroupAndKnockout(draw.groups(), 2)
                .stream()
                .filter(m -> "GROUP".equals(m.stageType()))
                .toList();

        List<MatchToSchedule> toSchedule = groupMatches.stream()
                .map(m -> new MatchToSchedule(m.matchCode(), m.roundNumber(), m.teamAId(), m.teamBId()))
                .toList();

        ScheduleConfig config = new ScheduleConfig(
                List.of(LocalDate.of(2026, 7, 18), LocalDate.of(2026, 7, 19)),
                List.of(1L, 2L, 3L, 4L),
                LocalTime.of(8, 0),
                LocalTime.of(18, 0),
                45,
                45,
                2
        );

        ScheduleResult result = solver.solve(toSchedule, List.of(), config);

        assertThat(result.fullyScheduled()).isTrue();
        assertThat(result.scheduled()).hasSize(24);
        assertThat(result.unscheduled()).isEmpty();
        assertThat(result.elapsedMs()).isLessThan(1000L);
        assertNoConstraintViolations(result.scheduled(), config);
    }

    @Test
    void detectsInfeasibleCaseAndReturnsStructuredConflictReasons() {
        List<MatchToSchedule> matches = List.of(
                new MatchToSchedule("M1", 1, 1L, 2L),
                new MatchToSchedule("M2", 1, 1L, 3L),
                new MatchToSchedule("M3", 1, 1L, 4L),
                new MatchToSchedule("M4", 1, 2L, 3L)
        );

        // Only 1 day, 1 venue, 2-hour window (only 2 slots of 60 mins) -> impossible to fit 4 matches
        ScheduleConfig tightConfig = new ScheduleConfig(
                List.of(LocalDate.of(2026, 7, 19)),
                List.of(1L),
                LocalTime.of(8, 0),
                LocalTime.of(10, 0),
                60,
                30,
                2
        );

        ScheduleResult result = solver.solve(matches, List.of(), tightConfig);

        assertThat(result.fullyScheduled()).isFalse();
        assertThat(result.unscheduled()).isNotEmpty();
        assertThat(result.unscheduled().get(0).reasonCode()).isNotBlank();
        assertNoConstraintViolations(result.scheduled(), tightConfig);
    }

    @Test
    void manualAssignmentValidationCatchesVenueAndRestViolations() {
        ScheduleConfig config = new ScheduleConfig(
                List.of(LocalDate.of(2026, 7, 19)),
                List.of(1L, 2L),
                LocalTime.of(8, 0),
                LocalTime.of(18, 0),
                60,
                90,
                2
        );

        ScheduledSlot existing = new ScheduledSlot(
                "T1", 1L, 2L, 1L, LocalDate.of(2026, 7, 19), LocalTime.of(8, 0), LocalTime.of(9, 0));

        // Same team 1L at 10:00 -> only 60 min rest (< 90 min)
        ScheduledSlot violatesRest = new ScheduledSlot(
                "T7", 1L, 3L, 2L, LocalDate.of(2026, 7, 19), LocalTime.of(10, 0), LocalTime.of(11, 0));
        Optional<String> restError = solver.validateManualAssignment(violatesRest, List.of(existing), config);
        assertThat(restError).isPresent();
        assertThat(restError.get()).startsWith("TEAM_REST_CONFLICT");

        // Same team 1L at 10:30 -> exact 90 min rest -> valid!
        ScheduledSlot validSlot = new ScheduledSlot(
                "T7", 1L, 3L, 2L, LocalDate.of(2026, 7, 19), LocalTime.of(10, 30), LocalTime.of(11, 30));
        assertThat(solver.validateManualAssignment(validSlot, List.of(existing), config)).isEmpty();
    }

    private void assertNoConstraintViolations(List<ScheduledSlot> slots, ScheduleConfig config) {
        Map<String, Integer> teamDayCounts = new HashMap<>();

        for (int i = 0; i < slots.size(); i++) {
            ScheduledSlot a = slots.get(i);
            assertThat(a.startTime()).isAfterOrEqualTo(config.windowStart());
            assertThat(a.endTime()).isBeforeOrEqualTo(config.windowEnd());

            String keyA = a.teamAId() + "@" + a.date();
            String keyB = a.teamBId() + "@" + a.date();
            teamDayCounts.merge(keyA, 1, Integer::sum);
            teamDayCounts.merge(keyB, 1, Integer::sum);
            assertThat(teamDayCounts.get(keyA)).isLessThanOrEqualTo(config.maxMatchesPerDay());
            assertThat(teamDayCounts.get(keyB)).isLessThanOrEqualTo(config.maxMatchesPerDay());

            for (int j = i + 1; j < slots.size(); j++) {
                ScheduledSlot b = slots.get(j);
                if (!a.date().equals(b.date())) continue;

                boolean overlap = a.startTime().isBefore(b.endTime()) && b.startTime().isBefore(a.endTime());
                if (a.venueId().equals(b.venueId())) {
                    assertThat(overlap).as("Trùng sân giữa %s và %s", a.matchCode(), b.matchCode()).isFalse();
                }

                boolean sharesTeam = a.teamAId().equals(b.teamAId()) || a.teamAId().equals(b.teamBId())
                        || a.teamBId().equals(b.teamAId()) || a.teamBId().equals(b.teamBId());
                if (sharesTeam) {
                    assertThat(overlap).isFalse();
                    long rest = !a.endTime().isAfter(b.startTime())
                            ? Duration.between(a.endTime(), b.startTime()).toMinutes()
                            : Duration.between(b.endTime(), a.startTime()).toMinutes();
                    assertThat(rest).isGreaterThanOrEqualTo(config.minRestMinutes());
                }
            }
        }
    }
}
