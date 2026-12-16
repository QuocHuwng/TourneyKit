package com.tourneykit.modules.schedule.solver;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Constraint-satisfaction schedule solver (F06):
 * Enforces no venue overlap, no team overlap, time window, min rest time, and max matches/team/day.
 * Uses round-ordered greedy placement with bounded backtracking, falling back to best partial schedule
 * with explicit conflict diagnostics (used by F15 AI conflict explainer).
 */
@Component
public class ConstraintScheduleSolver {

    private static final int MAX_BACKTRACK_STEPS = 8_000;

    private record CandidateSlot(LocalDate date, Long venueId, LocalTime start, LocalTime end) {}

    public ScheduleResult solve(
            List<MatchToSchedule> matchesToSchedule,
            List<ScheduledSlot> lockedSlots,
            ScheduleConfig config) {
        long t0 = System.nanoTime();
        validateConfig(config);

        List<CandidateSlot> candidates = buildCandidateSlots(config);
        List<MatchToSchedule> ordered = orderMatches(matchesToSchedule);
        List<ScheduledSlot> current = new ArrayList<>(lockedSlots != null ? lockedSlots : List.of());

        List<ScheduledSlot> bestPlacement = new ArrayList<>(current);
        int[] stepsUsed = {0};

        boolean solved = backtrack(0, ordered, candidates, config, current, bestPlacement, stepsUsed);
        List<ScheduledSlot> finalScheduled = solved ? current : bestPlacement;

        List<UnscheduledConflict> unscheduled = new ArrayList<>();
        if (!solved) {
            Map<String, ScheduledSlot> placedCodes = new HashMap<>();
            for (ScheduledSlot s : finalScheduled) {
                placedCodes.put(s.matchCode(), s);
            }
            for (MatchToSchedule m : ordered) {
                if (!placedCodes.containsKey(m.matchCode())) {
                    unscheduled.add(diagnoseConflict(m, candidates, finalScheduled, config));
                }
            }
        }

        long elapsedMs = Math.max(0L, (System.nanoTime() - t0) / 1_000_000L);
        return new ScheduleResult(
                unscheduled.isEmpty(),
                List.copyOf(finalScheduled),
                List.copyOf(unscheduled),
                elapsedMs
        );
    }

    /**
     * Validates a manual schedule edit by the Organizer (T15).
     * Returns Optional.empty() if valid, or a descriptive conflict reason if violated.
     */
    public Optional<String> validateManualAssignment(
            ScheduledSlot proposed,
            List<ScheduledSlot> existingSlots,
            ScheduleConfig config) {
        if (proposed.startTime().isBefore(config.windowStart())
                || proposed.endTime().isAfter(config.windowEnd())) {
            return Optional.of("OUT_OF_TIME_WINDOW: Khung giờ nằm ngoài khoảng "
                    + config.windowStart() + " - " + config.windowEnd());
        }

        int countA = 0;
        int countB = 0;
        for (ScheduledSlot s : existingSlots) {
            if (s.matchCode().equals(proposed.matchCode())) {
                continue;
            }
            if (!s.date().equals(proposed.date())) {
                continue;
            }
            if (s.venueId().equals(proposed.venueId())
                    && intervalsOverlap(s.startTime(), s.endTime(), proposed.startTime(), proposed.endTime())) {
                return Optional.of("VENUE_CONFLICT: Trùng sân với trận " + s.matchCode());
            }
            if (involvesTeam(s, proposed.teamAId())) {
                countA++;
                if (violatesRestOrOverlap(s, proposed.startTime(), proposed.endTime(), config.minRestMinutes())) {
                    return Optional.of("TEAM_REST_CONFLICT: Đội " + proposed.teamAId()
                            + " không đủ " + config.minRestMinutes() + " phút nghỉ so với trận " + s.matchCode());
                }
            }
            if (involvesTeam(s, proposed.teamBId())) {
                countB++;
                if (violatesRestOrOverlap(s, proposed.startTime(), proposed.endTime(), config.minRestMinutes())) {
                    return Optional.of("TEAM_REST_CONFLICT: Đội " + proposed.teamBId()
                            + " không đủ " + config.minRestMinutes() + " phút nghỉ so với trận " + s.matchCode());
                }
            }
        }

        if (countA >= config.maxMatchesPerDay()) {
            return Optional.of("MAX_MATCHES_PER_DAY: Đội " + proposed.teamAId()
                    + " đã đạt tối đa " + config.maxMatchesPerDay() + " trận trong ngày " + proposed.date());
        }
        if (countB >= config.maxMatchesPerDay()) {
            return Optional.of("MAX_MATCHES_PER_DAY: Đội " + proposed.teamBId()
                    + " đã đạt tối đa " + config.maxMatchesPerDay() + " trận trong ngày " + proposed.date());
        }
        return Optional.empty();
    }

    private boolean backtrack(
            int idx,
            List<MatchToSchedule> matches,
            List<CandidateSlot> candidates,
            ScheduleConfig config,
            List<ScheduledSlot> current,
            List<ScheduledSlot> bestPlacement,
            int[] stepsUsed) {
        if (current.size() > bestPlacement.size()) {
            bestPlacement.clear();
            bestPlacement.addAll(current);
        }
        if (idx == matches.size()) {
            return true;
        }
        if (stepsUsed[0] >= MAX_BACKTRACK_STEPS) {
            return false;
        }
        stepsUsed[0]++;

        MatchToSchedule m = matches.get(idx);
        for (CandidateSlot slot : candidates) {
            ScheduledSlot proposed = new ScheduledSlot(
                    m.matchCode(), m.teamAId(), m.teamBId(),
                    slot.venueId(), slot.date(), slot.start(), slot.end());
            if (isFeasible(proposed, current, config)) {
                current.add(proposed);
                if (backtrack(idx + 1, matches, candidates, config, current, bestPlacement, stepsUsed)) {
                    return true;
                }
                current.remove(current.size() - 1);
            }
        }
        return false;
    }

    private boolean isFeasible(ScheduledSlot proposed, List<ScheduledSlot> current, ScheduleConfig config) {
        int countA = 0;
        int countB = 0;
        for (ScheduledSlot s : current) {
            if (!s.date().equals(proposed.date())) {
                continue;
            }
            if (s.venueId().equals(proposed.venueId())
                    && intervalsOverlap(s.startTime(), s.endTime(), proposed.startTime(), proposed.endTime())) {
                return false;
            }
            if (involvesTeam(s, proposed.teamAId())) {
                countA++;
                if (countA >= config.maxMatchesPerDay()
                        || violatesRestOrOverlap(s, proposed.startTime(), proposed.endTime(), config.minRestMinutes())) {
                    return false;
                }
            }
            if (involvesTeam(s, proposed.teamBId())) {
                countB++;
                if (countB >= config.maxMatchesPerDay()
                        || violatesRestOrOverlap(s, proposed.startTime(), proposed.endTime(), config.minRestMinutes())) {
                    return false;
                }
            }
        }
        return true;
    }

    private UnscheduledConflict diagnoseConflict(
            MatchToSchedule m,
            List<CandidateSlot> candidates,
            List<ScheduledSlot> placed,
            ScheduleConfig config) {
        int venueBlocked = 0;
        int restBlocked = 0;
        int maxPerDayBlocked = 0;

        for (CandidateSlot c : candidates) {
            ScheduledSlot probe = new ScheduledSlot(
                    m.matchCode(), m.teamAId(), m.teamBId(),
                    c.venueId(), c.date(), c.start(), c.end());
            Optional<String> reason = validateManualAssignment(probe, placed, config);
            if (reason.isPresent()) {
                String r = reason.get();
                if (r.startsWith("VENUE_CONFLICT")) venueBlocked++;
                else if (r.startsWith("TEAM_REST_CONFLICT")) restBlocked++;
                else if (r.startsWith("MAX_MATCHES_PER_DAY")) maxPerDayBlocked++;
            }
        }

        if (maxPerDayBlocked >= restBlocked && maxPerDayBlocked > 0 && venueBlocked < candidates.size()) {
            return new UnscheduledConflict(
                    m.matchCode(), m.teamAId(), m.teamBId(), "MAX_MATCHES_PER_DAY",
                    "Không còn ngày trống vì một trong hai đội đã đạt giới hạn "
                            + config.maxMatchesPerDay() + " trận/ngày.");
        }
        if (restBlocked > 0 && venueBlocked < candidates.size()) {
            return new UnscheduledConflict(
                    m.matchCode(), m.teamAId(), m.teamBId(), "MIN_REST_VIOLATION",
                    "Các khung giờ còn sân trống đều vi phạm thời gian nghỉ tối thiểu "
                            + config.minRestMinutes() + " phút của đội.");
        }
        return new UnscheduledConflict(
                m.matchCode(), m.teamAId(), m.teamBId(), "INSUFFICIENT_VENUE_SLOTS",
                "Không đủ khung giờ/sân trống trong khoảng "
                        + config.windowStart() + " - " + config.windowEnd() + ".");
    }

    private List<CandidateSlot> buildCandidateSlots(ScheduleConfig config) {
        List<CandidateSlot> slots = new ArrayList<>();
        for (LocalDate date : config.dates()) {
            LocalTime cursor = config.windowStart();
            while (!cursor.plusMinutes(config.matchDurationMinutes()).isAfter(config.windowEnd())) {
                LocalTime end = cursor.plusMinutes(config.matchDurationMinutes());
                for (Long venueId : config.venueIds()) {
                    slots.add(new CandidateSlot(date, venueId, cursor, end));
                }
                cursor = end;
            }
        }
        return slots;
    }

    private List<MatchToSchedule> orderMatches(List<MatchToSchedule> matches) {
        Map<Long, Integer> degree = new HashMap<>();
        for (MatchToSchedule m : matches) {
            if (m.teamAId() != null) degree.merge(m.teamAId(), 1, Integer::sum);
            if (m.teamBId() != null) degree.merge(m.teamBId(), 1, Integer::sum);
        }
        List<MatchToSchedule> sorted = new ArrayList<>(matches);
        sorted.sort(Comparator.comparingInt(MatchToSchedule::roundNumber)
                .thenComparing(Comparator.comparingInt(
                        (MatchToSchedule m) -> degree.getOrDefault(m.teamAId(), 0)
                                + degree.getOrDefault(m.teamBId(), 0)).reversed())
                .thenComparing(MatchToSchedule::matchCode));
        return sorted;
    }

    private boolean involvesTeam(ScheduledSlot s, Long teamId) {
        if (teamId == null) return false;
        return teamId.equals(s.teamAId()) || teamId.equals(s.teamBId());
    }

    private boolean intervalsOverlap(LocalTime aStart, LocalTime aEnd, LocalTime bStart, LocalTime bEnd) {
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    private boolean violatesRestOrOverlap(ScheduledSlot existing, LocalTime start, LocalTime end, int minRestMinutes) {
        if (intervalsOverlap(existing.startTime(), existing.endTime(), start, end)) {
            return true;
        }
        if (!existing.endTime().isAfter(start)) {
            long rest = Duration.between(existing.endTime(), start).toMinutes();
            return rest < minRestMinutes;
        }
        long rest = Duration.between(end, existing.startTime()).toMinutes();
        return rest < minRestMinutes;
    }

    private void validateConfig(ScheduleConfig config) {
        if (config == null || config.dates().isEmpty() || config.venueIds().isEmpty()) {
            throw new IllegalArgumentException("Cần ít nhất 1 ngày thi đấu và 1 sân thi đấu");
        }
        if (config.matchDurationMinutes() <= 0 || config.maxMatchesPerDay() <= 0) {
            throw new IllegalArgumentException("Thời lượng trận và số trận tối đa/ngày phải > 0");
        }
        if (!config.windowStart().isBefore(config.windowEnd())) {
            throw new IllegalArgumentException("Khung giờ bắt đầu phải trước khung giờ kết thúc");
        }
    }
}
