package com.tourneykit.modules.schedule;

import static org.assertj.core.api.Assertions.assertThat;

import com.tourneykit.modules.schedule.service.ScheduleConstraintValidator;
import com.tourneykit.modules.schedule.solver.ConstraintScheduleSolver;
import com.tourneykit.modules.schedule.solver.ScheduleConfig;
import com.tourneykit.modules.schedule.solver.ScheduledSlot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ScheduleConstraintValidatorTest {

    private final ScheduleConstraintValidator validator =
            new ScheduleConstraintValidator(new ConstraintScheduleSolver());

    private final LocalDate day1 = LocalDate.of(2026, 7, 19);
    private final ScheduleConfig baseConfig = new ScheduleConfig(
            List.of(day1),
            List.of(1L, 2L),
            LocalTime.of(8, 0),
            LocalTime.of(18, 0),
            60,
            60,
            2
    );
    private final Map<Long, String> teamNames = Map.of(
            1L, "FC Alpha",
            2L, "FC Beta",
            3L, "FC Gamma",
            4L, "FC Delta"
    );
    private final Map<Long, String> venueNames = Map.of(
            1L, "Sân 1",
            2L, "Sân 2"
    );

    @Test
    void rejectsVenueOverlapConflict() {
        ScheduledSlot existing = new ScheduledSlot("M1", 1L, 2L, 1L, day1, LocalTime.of(8, 0), LocalTime.of(9, 0));
        ScheduledSlot proposed = new ScheduledSlot("M2", 3L, 4L, 1L, day1, LocalTime.of(8, 30), LocalTime.of(9, 30));

        Optional<String> err = validator.validate(proposed, List.of(existing), baseConfig, teamNames, venueNames);
        assertThat(err).isPresent();
        assertThat(err.get()).startsWith("VENUE_CONFLICT").contains("Sân 1").contains("M1");
    }

    @Test
    void rejectsTeamOverlapConflict() {
        ScheduledSlot existing = new ScheduledSlot("M1", 1L, 2L, 1L, day1, LocalTime.of(8, 0), LocalTime.of(9, 0));
        ScheduledSlot proposed = new ScheduledSlot("M2", 1L, 3L, 2L, day1, LocalTime.of(8, 30), LocalTime.of(9, 30));

        Optional<String> err = validator.validate(proposed, List.of(existing), baseConfig, teamNames, venueNames);
        assertThat(err).isPresent();
        assertThat(err.get()).startsWith("TEAM_OVERLAP_CONFLICT").contains("FC Alpha");
    }

    @Test
    void rejectsInsufficientRestTimeConflict() {
        ScheduledSlot existing = new ScheduledSlot("M1", 1L, 2L, 1L, day1, LocalTime.of(8, 0), LocalTime.of(9, 0));
        // Only 30 mins rest (< 60 mins)
        ScheduledSlot proposed = new ScheduledSlot("M2", 1L, 3L, 2L, day1, LocalTime.of(9, 30), LocalTime.of(10, 30));

        Optional<String> err = validator.validate(proposed, List.of(existing), baseConfig, teamNames, venueNames);
        assertThat(err).isPresent();
        assertThat(err.get()).startsWith("TEAM_REST_CONFLICT").contains("FC Alpha").contains("30 phút");
    }

    @Test
    void rejectsMaxMatchesPerDayConflict() {
        ScheduledSlot m1 = new ScheduledSlot("M1", 1L, 2L, 1L, day1, LocalTime.of(8, 0), LocalTime.of(9, 0));
        ScheduledSlot m2 = new ScheduledSlot("M2", 1L, 3L, 1L, day1, LocalTime.of(10, 30), LocalTime.of(11, 30));
        // 3rd match for team 1 on same day (max = 2)
        ScheduledSlot m3 = new ScheduledSlot("M3", 1L, 4L, 2L, day1, LocalTime.of(14, 0), LocalTime.of(15, 0));

        Optional<String> err = validator.validate(m3, List.of(m1, m2), baseConfig, teamNames, venueNames);
        assertThat(err).isPresent();
        assertThat(err.get()).startsWith("MAX_MATCHES_PER_DAY").contains("FC Alpha");
    }

    @Test
    void rejectsOutOfTimeWindowConflict() {
        ScheduledSlot early = new ScheduledSlot("M1", 1L, 2L, 1L, day1, LocalTime.of(7, 30), LocalTime.of(8, 30));
        Optional<String> earlyErr = validator.validate(early, List.of(), baseConfig, teamNames, venueNames);
        assertThat(earlyErr).isPresent();
        assertThat(earlyErr.get()).startsWith("OUT_OF_TIME_WINDOW");

        ScheduledSlot late = new ScheduledSlot("M2", 1L, 2L, 1L, day1, LocalTime.of(17, 30), LocalTime.of(18, 30));
        Optional<String> lateErr = validator.validate(late, List.of(), baseConfig, teamNames, venueNames);
        assertThat(lateErr).isPresent();
        assertThat(lateErr.get()).startsWith("OUT_OF_TIME_WINDOW");
    }

    @Test
    void acceptsValidSlotSatisfyingAll5Constraints() {
        ScheduledSlot existing = new ScheduledSlot("M1", 1L, 2L, 1L, day1, LocalTime.of(8, 0), LocalTime.of(9, 0));
        // Exact 60 min rest, different venue, within 08:00-18:00, 2nd match of day
        ScheduledSlot valid = new ScheduledSlot("M2", 1L, 3L, 2L, day1, LocalTime.of(10, 0), LocalTime.of(11, 0));

        Optional<String> err = validator.validate(valid, List.of(existing), baseConfig, teamNames, venueNames);
        assertThat(err).isEmpty();
    }
}
