package com.tourneykit.modules.schedule.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.AutoScheduleRequest;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.AutoScheduleResponse;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.ManualScheduleRequest;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.ScheduleConflictDto;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.ScheduledMatchDto;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.TournamentScheduleResponse;
import com.tourneykit.modules.schedule.dto.ScheduleDtos.VenueSummaryDto;
import com.tourneykit.modules.schedule.solver.ConstraintScheduleSolver;
import com.tourneykit.modules.schedule.solver.MatchToSchedule;
import com.tourneykit.modules.schedule.solver.ScheduleConfig;
import com.tourneykit.modules.schedule.solver.ScheduleResult;
import com.tourneykit.modules.schedule.solver.ScheduledSlot;
import com.tourneykit.modules.schedule.solver.UnscheduledConflict;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ScheduleService {

    private static final int MAX_SCHEDULE_SPAN_DAYS = 60;

    private final TournamentRepository tournamentRepository;
    private final TournamentEventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final StageRepository stageRepository;
    private final TournamentGroupRepository groupRepository;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ConstraintScheduleSolver solver;
    private final ScheduleConstraintValidator constraintValidator;
    private final TournamentAccessGuard accessGuard;
    private final AuditService auditService;

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public AutoScheduleResponse autoSchedule(Long tournamentId, AutoScheduleRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        // Lock tournament row to serialize concurrent schedule operations across all events/venues
        Tournament tournament = tournamentRepository.findByIdForUpdate(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        if (tournament.isLocked() || "COMPLETED".equalsIgnoreCase(tournament.getStatus())) {
            throw new AppException(ErrorCode.TOURNAMENT_LOCKED,
                    "Giải đấu đã khóa hoặc đã kết thúc, không thể xếp lịch tự động");
        }

        Long eventId = req != null ? req.eventId() : null;
        if (eventId != null) {
            eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Nội dung thi đấu không thuộc giải đấu này"));
        }

        List<Venue> activeVenues = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(tournamentId);
        if (activeVenues.isEmpty()) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Giải đấu chưa có sân thi đấu nào đang hoạt động. Vui lòng thêm ít nhất 1 sân trước khi xếp lịch.");
        }

        validateTournamentScheduleSettings(tournament);
        List<LocalDate> dates = resolveScheduleDates(tournament, req);

        boolean overwriteScheduled = req != null && Boolean.TRUE.equals(req.overwriteScheduled());

        List<Match> allTournamentMatches = matchRepository
                .findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId);

        List<Match> eventMatches = allTournamentMatches.stream()
                .filter(m -> Objects.equals(m.getEventId(), eventId))
                .toList();

        List<Match> nonByeEventMatches = eventMatches.stream()
                .filter(m -> !m.isBye() && !"BYE".equalsIgnoreCase(m.getStatus()))
                .toList();

        if (nonByeEventMatches.isEmpty()) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Chưa có trận đấu nào cho nội dung này. Vui lòng thực hiện bốc thăm và sinh trận trước.");
        }

        int preservedCompletedCount = (int) nonByeEventMatches.stream()
                .filter(m -> "COMPLETED".equalsIgnoreCase(m.getStatus()))
                .count();

        List<Match> targetMatches = nonByeEventMatches.stream()
                .filter(m -> !"COMPLETED".equalsIgnoreCase(m.getStatus()))
                .filter(m -> overwriteScheduled || !hasAssignedSchedule(m))
                .toList();

        Set<Long> targetMatchIds = targetMatches.stream()
                .map(Match::getId)
                .collect(Collectors.toSet());

        // Build locked slots from all other scheduled/completed matches across the ENTIRE tournament
        // (protects COMPLETED matches, kept SCHEDULED matches, and other events sharing the same venues)
        List<ScheduledSlot> lockedSlots = allTournamentMatches.stream()
                .filter(m -> !targetMatchIds.contains(m.getId()))
                .filter(this::hasAssignedSchedule)
                .map(this::toScheduledSlot)
                .toList();

        LookupContext lookup = loadLookupContext(tournamentId);

        if (targetMatches.isEmpty()) {
            return new AutoScheduleResponse(
                    tournamentId,
                    eventId,
                    true,
                    0,
                    0,
                    0,
                    preservedCompletedCount,
                    0L,
                    nonByeEventMatches.stream().map(m -> toMatchDto(m, lookup)).toList(),
                    List.of()
            );
        }

        ScheduleConfig config = new ScheduleConfig(
                dates,
                activeVenues.stream().map(Venue::getId).toList(),
                tournament.getTimeWindowStart(),
                tournament.getTimeWindowEnd(),
                tournament.getMatchDurationMinutes(),
                tournament.getMinRestMinutes(),
                tournament.getMaxMatchesPerDay()
        );

        List<MatchToSchedule> toSchedule = targetMatches.stream()
                .map(m -> new MatchToSchedule(
                        m.getMatchCode(),
                        m.getRoundNumber(),
                        m.getTeamAId(),
                        m.getTeamBId()))
                .toList();

        ScheduleResult result = solver.solve(toSchedule, lockedSlots, config);

        Map<String, Match> targetByCode = targetMatches.stream()
                .collect(Collectors.toMap(Match::getMatchCode, m -> m));
        Map<String, ScheduledSlot> placedTargets = new HashMap<>();
        for (ScheduledSlot slot : result.scheduled()) {
            if (targetByCode.containsKey(slot.matchCode())) {
                placedTargets.put(slot.matchCode(), slot);
            }
        }

        // Verify every newly placed slot through the shared 5-constraint validator
        List<ScheduledSlot> runningSlots = new ArrayList<>(lockedSlots);
        List<Match> updatedMatches = new ArrayList<>();
        List<ScheduleConflictDto> conflicts = new ArrayList<>();

        for (Match match : targetMatches) {
            ScheduledSlot slot = placedTargets.get(match.getMatchCode());
            if (slot != null) {
                Optional<String> violation = constraintValidator.validate(
                        slot, runningSlots, config, lookup.teamNames(), lookup.venueNames());
                if (violation.isPresent()) {
                    conflicts.add(new ScheduleConflictDto(
                            match.getId(),
                            match.getMatchCode(),
                            match.getTeamAId(),
                            lookup.teamName(match.getTeamAId()),
                            match.getTeamBId(),
                            lookup.teamName(match.getTeamBId()),
                            "CONSTRAINT_VIOLATION",
                            violation.get()));
                    clearSchedule(match);
                    updatedMatches.add(match);
                } else {
                    match.setVenueId(slot.venueId());
                    match.setScheduledDate(slot.date());
                    match.setScheduledStartTime(slot.startTime());
                    match.setScheduledEndTime(slot.endTime());
                    match.setStatus("SCHEDULED");
                    updatedMatches.add(match);
                    runningSlots.add(slot);
                }
            } else if (overwriteScheduled) {
                clearSchedule(match);
                updatedMatches.add(match);
            }
        }

        for (UnscheduledConflict c : result.unscheduled()) {
            Match m = targetByCode.get(c.matchCode());
            conflicts.add(new ScheduleConflictDto(
                    m != null ? m.getId() : null,
                    c.matchCode(),
                    c.teamAId(),
                    lookup.teamName(c.teamAId()),
                    c.teamBId(),
                    lookup.teamName(c.teamBId()),
                    c.reasonCode(),
                    c.detail()));
        }

        if (!updatedMatches.isEmpty()) {
            matchRepository.saveAllAndFlush(updatedMatches);
        }

        int scheduledCount = targetMatches.size() - conflicts.size();

        auditService.record(
                tournamentId,
                actor,
                "AUTO_SCHEDULE: event=" + (eventId != null ? eventId : "LEGACY")
                        + ", scheduled=" + scheduledCount + "/" + targetMatches.size()
                        + ", conflicts=" + conflicts.size(),
                "TOURNAMENT",
                String.valueOf(tournamentId),
                "INFO"
        );

        List<ScheduledMatchDto> matchDtos = nonByeEventMatches.stream()
                .map(m -> toMatchDto(m, lookup))
                .toList();

        return new AutoScheduleResponse(
                tournamentId,
                eventId,
                conflicts.isEmpty(),
                targetMatches.size(),
                scheduledCount,
                conflicts.size(),
                preservedCompletedCount,
                result.elapsedMs(),
                matchDtos,
                conflicts
        );
    }

    @Transactional(readOnly = true)
    public TournamentScheduleResponse getSchedule(
            Long tournamentId,
            LocalDate date,
            Long eventId,
            String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        Tournament tournament = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        if (eventId != null) {
            eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Nội dung thi đấu không thuộc giải đấu này"));
        }

        List<Venue> activeVenues = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(tournamentId);
        List<Match> scopedMatches = eventId != null
                ? matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                        tournamentId, eventId)
                : matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId);

        List<Match> nonByeMatches = scopedMatches.stream()
                .filter(m -> !m.isBye() && !"BYE".equalsIgnoreCase(m.getStatus()))
                .toList();

        LookupContext lookup = loadLookupContext(tournamentId);

        TreeSet<LocalDate> allDates = new TreeSet<>();
        if (tournament.getStartDate() != null) {
            LocalDate end = tournament.getEndDate() != null ? tournament.getEndDate() : tournament.getStartDate();
            if (!end.isBefore(tournament.getStartDate())
                    && ChronoUnit.DAYS.between(tournament.getStartDate(), end) <= MAX_SCHEDULE_SPAN_DAYS) {
                for (LocalDate d = tournament.getStartDate(); !d.isAfter(end); d = d.plusDays(1)) {
                    allDates.add(d);
                }
            }
        }
        for (Match m : nonByeMatches) {
            if (m.getScheduledDate() != null) {
                allDates.add(m.getScheduledDate());
            }
        }

        List<ScheduledMatchDto> scheduled = nonByeMatches.stream()
                .filter(this::hasAssignedSchedule)
                .filter(m -> date == null || date.equals(m.getScheduledDate()))
                .sorted(Comparator.comparing(Match::getScheduledDate)
                        .thenComparing(Match::getScheduledStartTime)
                        .thenComparing(Match::getVenueId)
                        .thenComparing(Match::getMatchCode))
                .map(m -> toMatchDto(m, lookup))
                .toList();

        List<ScheduledMatchDto> unscheduled = nonByeMatches.stream()
                .filter(m -> !hasAssignedSchedule(m))
                .map(m -> toMatchDto(m, lookup))
                .toList();

        int totalScheduledAllDates = (int) nonByeMatches.stream().filter(this::hasAssignedSchedule).count();
        int completedCount = (int) nonByeMatches.stream()
                .filter(m -> "COMPLETED".equalsIgnoreCase(m.getStatus()))
                .count();

        List<VenueSummaryDto> venueDtos = activeVenues.stream()
                .map(v -> new VenueSummaryDto(v.getId(), v.getName(), v.getLocationNote(), v.isActive()))
                .toList();

        return new TournamentScheduleResponse(
                tournamentId,
                eventId,
                date,
                venueDtos,
                new ArrayList<>(allDates),
                tournament.getTimeWindowStart(),
                tournament.getTimeWindowEnd(),
                tournament.getMatchDurationMinutes(),
                tournament.getMinRestMinutes(),
                tournament.getMaxMatchesPerDay(),
                nonByeMatches.size(),
                totalScheduledAllDates,
                unscheduled.size(),
                completedCount,
                scheduled,
                unscheduled
        );
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public ScheduledMatchDto manualUpdateSchedule(
            Long tournamentId,
            Long matchId,
            ManualScheduleRequest req,
            String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        // Lock tournament row to prevent concurrent schedule edits from creating venue/team double-bookings
        Tournament tournament = tournamentRepository.findByIdForUpdate(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        if (tournament.isLocked() || "COMPLETED".equalsIgnoreCase(tournament.getStatus())) {
            throw new AppException(ErrorCode.TOURNAMENT_LOCKED,
                    "Giải đấu đã khóa hoặc đã kết thúc, không thể chỉnh sửa lịch thi đấu");
        }

        Match match = matchRepository.findByIdAndTournamentId(matchId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy trận đấu thuộc giải đấu này"));

        if ("COMPLETED".equalsIgnoreCase(match.getStatus())) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Không thể chỉnh sửa lịch của trận đấu đã hoàn thành (" + match.getMatchCode() + ")");
        }
        if (match.isBye() || "BYE".equalsIgnoreCase(match.getStatus())) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Không thể xếp lịch cho trận BYE (" + match.getMatchCode() + ")");
        }

        Venue venue = venueRepository.findByIdAndTournamentId(req.venueId(), tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Sân thi đấu không thuộc giải đấu này"));
        if (!venue.isActive()) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Sân thi đấu \"" + venue.getName() + "\" hiện đang tạm ngưng hoạt động");
        }

        validateTournamentScheduleSettings(tournament);

        LocalTime startTime = req.scheduledStartTime();
        LocalTime endTime = req.scheduledEndTime() != null
                ? req.scheduledEndTime()
                : startTime.plusMinutes(tournament.getMatchDurationMinutes());

        if (!startTime.isBefore(endTime)) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Giờ kết thúc phải sau giờ bắt đầu trong cùng ngày");
        }

        // Load all other scheduled/completed matches in the tournament to enforce all 5 hard constraints
        List<ScheduledSlot> existingSlots = matchRepository
                .findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId)
                .stream()
                .filter(m -> !m.getId().equals(match.getId()))
                .filter(this::hasAssignedSchedule)
                .map(this::toScheduledSlot)
                .toList();

        ScheduledSlot proposed = new ScheduledSlot(
                match.getMatchCode(),
                match.getTeamAId(),
                match.getTeamBId(),
                venue.getId(),
                req.scheduledDate(),
                startTime,
                endTime
        );

        ScheduleConfig config = new ScheduleConfig(
                List.of(req.scheduledDate()),
                List.of(venue.getId()),
                tournament.getTimeWindowStart(),
                tournament.getTimeWindowEnd(),
                tournament.getMatchDurationMinutes(),
                tournament.getMinRestMinutes(),
                tournament.getMaxMatchesPerDay()
        );

        LookupContext lookup = loadLookupContext(tournamentId);
        Optional<String> violation = constraintValidator.validate(
                proposed, existingSlots, config, lookup.teamNames(), lookup.venueNames());

        if (violation.isPresent()) {
            throw new AppException(ErrorCode.CONFLICT, violation.get());
        }

        match.setVenueId(venue.getId());
        match.setScheduledDate(req.scheduledDate());
        match.setScheduledStartTime(startTime);
        match.setScheduledEndTime(endTime);
        match.setStatus("SCHEDULED");
        matchRepository.saveAndFlush(match);

        auditService.record(
                tournamentId,
                actor,
                "MANUAL_SCHEDULE_UPDATE: match=" + match.getMatchCode()
                        + ", venue=" + venue.getName()
                        + ", slot=" + req.scheduledDate() + " " + startTime + "-" + endTime,
                "MATCH",
                String.valueOf(match.getId()),
                "INFO"
        );

        return toMatchDto(match, lookup);
    }

    private void validateTournamentScheduleSettings(Tournament tournament) {
        if (tournament.getTimeWindowStart() == null || tournament.getTimeWindowEnd() == null
                || !tournament.getTimeWindowStart().isBefore(tournament.getTimeWindowEnd())) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Khung giờ thi đấu của giải không hợp lệ (giờ bắt đầu phải trước giờ kết thúc)");
        }
        if (tournament.getMatchDurationMinutes() <= 0) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Thời lượng mỗi trận phải lớn hơn 0 phút");
        }
        if (tournament.getMinRestMinutes() < 0) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Thời gian nghỉ tối thiểu không được âm");
        }
        if (tournament.getMaxMatchesPerDay() <= 0) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Số trận tối đa mỗi đội/ngày phải lớn hơn 0");
        }
    }

    private List<LocalDate> resolveScheduleDates(Tournament tournament, AutoScheduleRequest req) {
        LocalDate start = req != null && req.startDate() != null ? req.startDate() : tournament.getStartDate();
        LocalDate end = req != null && req.endDate() != null ? req.endDate() : tournament.getEndDate();

        if (start == null && end == null) {
            start = LocalDate.now();
            end = start.plusDays(2);
        } else if (start != null && end == null) {
            end = start;
        } else if (start == null) {
            start = end;
        }

        if (end.isBefore(start)) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Ngày kết thúc không được trước ngày bắt đầu");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_SCHEDULE_SPAN_DAYS) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Khoảng ngày xếp lịch không được vượt quá " + MAX_SCHEDULE_SPAN_DAYS + " ngày");
        }

        List<LocalDate> dates = new ArrayList<>((int) days);
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            dates.add(d);
        }
        return dates;
    }

    private boolean hasAssignedSchedule(Match m) {
        return m.getVenueId() != null
                && m.getScheduledDate() != null
                && m.getScheduledStartTime() != null
                && m.getScheduledEndTime() != null;
    }

    private void clearSchedule(Match m) {
        m.setVenueId(null);
        m.setScheduledDate(null);
        m.setScheduledStartTime(null);
        m.setScheduledEndTime(null);
        m.setStatus("UNSCHEDULED");
    }

    private ScheduledSlot toScheduledSlot(Match m) {
        return new ScheduledSlot(
                m.getMatchCode(),
                m.getTeamAId(),
                m.getTeamBId(),
                m.getVenueId(),
                m.getScheduledDate(),
                m.getScheduledStartTime(),
                m.getScheduledEndTime()
        );
    }

    private LookupContext loadLookupContext(Long tournamentId) {
        Map<Long, String> eventNames = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentEvent::getId, TournamentEvent::getName, (a, b) -> a));
        Map<Long, Stage> stages = stageRepository.findByTournamentIdOrderByStageOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Stage::getId, s -> s, (a, b) -> a));
        Map<Long, String> groupNames = groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName, (a, b) -> a));
        Map<Long, String> teamNames = teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));
        Map<Long, String> venueNames = venueRepository.findByTournamentIdOrderByIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Venue::getId, Venue::getName, (a, b) -> a));
        return new LookupContext(eventNames, stages, groupNames, teamNames, venueNames);
    }

    private ScheduledMatchDto toMatchDto(Match m, LookupContext ctx) {
        Stage stage = ctx.stages().get(m.getStageId());
        return new ScheduledMatchDto(
                m.getId(),
                m.getMatchCode(),
                m.getEventId(),
                m.getEventId() != null ? ctx.eventNames().get(m.getEventId()) : null,
                m.getStageId(),
                stage != null ? stage.getStageType() : null,
                stage != null ? stage.getName() : null,
                m.getGroupId(),
                m.getGroupId() != null ? ctx.groupNames().get(m.getGroupId()) : null,
                m.getRoundNumber(),
                m.getMatchOrder(),
                m.getTeamAId(),
                ctx.teamName(m.getTeamAId()),
                m.getTeamBId(),
                ctx.teamName(m.getTeamBId()),
                m.getVenueId(),
                m.getVenueId() != null ? ctx.venueNames().get(m.getVenueId()) : null,
                m.getScheduledDate(),
                m.getScheduledStartTime(),
                m.getScheduledEndTime(),
                m.getStatus(),
                m.isBye()
        );
    }

    private record LookupContext(
            Map<Long, String> eventNames,
            Map<Long, Stage> stages,
            Map<Long, String> groupNames,
            Map<Long, String> teamNames,
            Map<Long, String> venueNames
    ) {
        String teamName(Long teamId) {
            if (teamId == null) return "TBD";
            return teamNames.getOrDefault(teamId, "Đội #" + teamId);
        }
    }
}
