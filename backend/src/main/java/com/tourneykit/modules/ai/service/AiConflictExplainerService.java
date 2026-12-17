package com.tourneykit.modules.ai.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.ConflictInputItem;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.ConflictSuggestionDto;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.ExplainConflictsRequest;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.ExplainConflictsResponse;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiFeatureType;
import com.tourneykit.modules.ai.service.AiGatewayService.AiGatewayRequest;
import com.tourneykit.modules.ai.service.AiGatewayService.AiGatewayResult;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.schedule.service.ScheduleConstraintValidator;
import com.tourneykit.modules.schedule.solver.ScheduleConfig;
import com.tourneykit.modules.schedule.solver.ScheduledSlot;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * T17 — AI Schedule Conflict Explanation & Verified Slot Suggestions (READ-ONLY).
 * - Never modifies ConstraintScheduleSolver or mutates database records.
 * - Uses B3's ScheduleConstraintValidator to verify every suggested alternative slot
 *   satisfies all 5 hard constraints before presenting it to the Organizer.
 */
@Service
@RequiredArgsConstructor
public class AiConflictExplainerService {

    private static final String EXPLAINER_SYSTEM_PROMPT = """
            Bạn là chuyên gia phân tích xung đột lịch thi đấu của TourneyKit (chế độ READ-ONLY).
            Dựa trên cấu hình giải đấu, danh sách trận bị xung đột và các khung giờ gợi ý ĐÃ ĐƯỢC HỆ THỐNG KIỂM CHỨNG:
            1. Giải thích ngắn gọn, rõ ràng nguyên nhân chính gây xung đột (trùng sân, thiếu thời gian nghỉ, quá số trận/ngày, hẹp khung giờ).
            2. Tóm tắt hướng xử lý khả thi nhất cho Ban tổ chức.
            Tuyệt đối KHÔNG tự bịa khung giờ mới ngoài danh sách gợi ý đã kiểm chứng và KHÔNG tuyên bố đã thay đổi lịch.
            """;

    private final TournamentRepository tournamentRepository;
    private final TournamentEventRepository eventRepository;
    private final VenueRepository venueRepository;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ScheduleConstraintValidator constraintValidator;
    private final TournamentAccessGuard accessGuard;
    private final AiGatewayService aiGatewayService;

    @Transactional(readOnly = true)
    public ExplainConflictsResponse explainConflicts(
            Long tournamentId,
            ExplainConflictsRequest req,
            String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        Tournament tournament = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        Long eventId = req != null ? req.eventId() : null;
        if (eventId != null) {
            eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Nội dung thi đấu không thuộc giải đấu này"));
        }

        List<Venue> activeVenues = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(tournamentId);
        List<Match> allMatches = matchRepository
                .findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId);

        Map<Long, String> teamNames = teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));
        Map<Long, String> venueNames = activeVenues.stream()
                .collect(Collectors.toMap(Venue::getId, Venue::getName, (a, b) -> a));

        Map<String, Match> matchesByCode = allMatches.stream()
                .collect(Collectors.toMap(Match::getMatchCode, m -> m, (a, b) -> a));

        // Resolve target conflicted matches
        List<ConflictInputItem> effectiveConflicts = new ArrayList<>();
        if (req != null && req.conflicts() != null && !req.conflicts().isEmpty()) {
            for (ConflictInputItem item : req.conflicts()) {
                if (item.matchCode() != null && matchesByCode.containsKey(item.matchCode())) {
                    effectiveConflicts.add(item);
                }
            }
        } else {
            for (Match m : allMatches) {
                if (!m.isBye()
                        && !"COMPLETED".equalsIgnoreCase(m.getStatus())
                        && m.getVenueId() == null
                        && (eventId == null || Objects.equals(eventId, m.getEventId()))) {
                    effectiveConflicts.add(new ConflictInputItem(
                            m.getId(), m.getMatchCode(), "UNSCHEDULED",
                            "Trận chưa có khung giờ trống thỏa mãn 5 ràng buộc cứng."));
                }
            }
        }

        if (effectiveConflicts.isEmpty()) {
            return new ExplainConflictsResponse(
                    tournamentId,
                    eventId,
                    0,
                    "Hiện không có trận đấu nào bị xung đột hoặc chưa xếp lịch trong phạm vi đã chọn.",
                    "NO_CONFLICTS",
                    false,
                    0,
                    0,
                    List.of()
            );
        }

        List<ScheduledSlot> existingSlots = allMatches.stream()
                .filter(m -> m.getVenueId() != null && m.getScheduledDate() != null
                        && m.getScheduledStartTime() != null && m.getScheduledEndTime() != null)
                .map(m -> new ScheduledSlot(
                        m.getMatchCode(), m.getTeamAId(), m.getTeamBId(),
                        m.getVenueId(), m.getScheduledDate(),
                        m.getScheduledStartTime(), m.getScheduledEndTime()))
                .toList();

        // Compute real, 5-constraint-verified candidate slot suggestions (searching tournament dates + 2 extra days)
        List<ConflictSuggestionDto> verifiedSuggestions = findVerifiedSuggestions(
                tournament, activeVenues, effectiveConflicts, matchesByCode, existingSlots, teamNames, venueNames);

        String context = buildConflictContext(
                tournament, activeVenues, effectiveConflicts, matchesByCode, verifiedSuggestions, teamNames);

        AiGatewayResult aiResult = aiGatewayService.execute(new AiGatewayRequest(
                AiFeatureType.CONFLICT_EXPLAINER,
                actor.getId(),
                tournamentId,
                EXPLAINER_SYSTEM_PROMPT,
                "Hãy giải thích nguyên nhân xung đột lịch và gợi ý phương án xử lý tốt nhất cho "
                        + effectiveConflicts.size() + " trận chưa xếp được.",
                context,
                true
        ));

        String explanation = "OFFLINE_FALLBACK".equals(aiResult.providerMode())
                ? buildDeterministicExplanation(tournament, effectiveConflicts, verifiedSuggestions)
                : aiResult.text();

        return new ExplainConflictsResponse(
                tournamentId,
                eventId,
                effectiveConflicts.size(),
                explanation,
                aiResult.providerMode(),
                aiResult.cacheHit(),
                aiResult.promptTokens(),
                aiResult.completionTokens(),
                verifiedSuggestions
        );
    }

    private List<ConflictSuggestionDto> findVerifiedSuggestions(
            Tournament tournament,
            List<Venue> activeVenues,
            List<ConflictInputItem> conflicts,
            Map<String, Match> matchesByCode,
            List<ScheduledSlot> existingSlots,
            Map<Long, String> teamNames,
            Map<Long, String> venueNames) {
        if (activeVenues.isEmpty()) return List.of();

        LocalDate baseStart = tournament.getStartDate() != null ? tournament.getStartDate() : LocalDate.now();
        LocalDate baseEnd = tournament.getEndDate() != null ? tournament.getEndDate() : baseStart;
        // Include up to 2 extra overflow days so Organizer always gets actionable relief suggestions
        List<LocalDate> searchDates = new ArrayList<>();
        for (LocalDate d = baseStart; !d.isAfter(baseEnd.plusDays(2)) && searchDates.size() < 14; d = d.plusDays(1)) {
            searchDates.add(d);
        }

        ScheduleConfig config = new ScheduleConfig(
                searchDates,
                activeVenues.stream().map(Venue::getId).toList(),
                tournament.getTimeWindowStart(),
                tournament.getTimeWindowEnd(),
                tournament.getMatchDurationMinutes(),
                tournament.getMinRestMinutes(),
                tournament.getMaxMatchesPerDay()
        );

        List<ConflictSuggestionDto> suggestions = new ArrayList<>();
        int dur = Math.max(15, tournament.getMatchDurationMinutes());

        for (ConflictInputItem item : conflicts.stream().limit(5).toList()) {
            Match match = matchesByCode.get(item.matchCode());
            if (match == null) continue;

            int foundForMatch = 0;
            outer:
            for (LocalDate date : searchDates) {
                LocalTime cursor = tournament.getTimeWindowStart();
                while (!cursor.plusMinutes(dur).isAfter(tournament.getTimeWindowEnd())) {
                    LocalTime end = cursor.plusMinutes(dur);
                    for (Venue v : activeVenues) {
                        ScheduledSlot probe = new ScheduledSlot(
                                match.getMatchCode(),
                                match.getTeamAId(),
                                match.getTeamBId(),
                                v.getId(),
                                date,
                                cursor,
                                end
                        );
                        Optional<String> violation = constraintValidator.validate(
                                probe, existingSlots, config, teamNames, venueNames);
                        if (violation.isEmpty()) {
                            boolean isOverflowDay = date.isAfter(baseEnd);
                            suggestions.add(new ConflictSuggestionDto(
                                    match.getId(),
                                    match.getMatchCode(),
                                    v.getId(),
                                    v.getName(),
                                    date,
                                    cursor,
                                    end,
                                    "Chuyển " + match.getMatchCode() + " sang " + cursor + " ngày " + date,
                                    v.getName() + " · Đã kiểm chứng thỏa 5 ràng buộc cứng"
                                            + (isOverflowDay ? " (mở rộng thêm ngày)" : "")
                            ));
                            foundForMatch++;
                            if (foundForMatch >= 2 || suggestions.size() >= 6) {
                                break outer;
                            }
                        }
                    }
                    cursor = end;
                }
            }
        }
        return suggestions;
    }

    private String buildConflictContext(
            Tournament t,
            List<Venue> venues,
            List<ConflictInputItem> conflicts,
            Map<String, Match> matchesByCode,
            List<ConflictSuggestionDto> suggestions,
            Map<Long, String> teamNames) {
        StringBuilder sb = new StringBuilder();
        sb.append("Cấu hình giải: ").append(venues.size()).append(" sân, khung giờ ")
                .append(t.getTimeWindowStart()).append("-").append(t.getTimeWindowEnd())
                .append(", thời lượng ").append(t.getMatchDurationMinutes()).append(" phút, nghỉ tối thiểu ")
                .append(t.getMinRestMinutes()).append(" phút, tối đa ")
                .append(t.getMaxMatchesPerDay()).append(" trận/đội/ngày.\n");
        sb.append("Danh sách trận xung đột (").append(conflicts.size()).append("):\n");
        for (ConflictInputItem c : conflicts) {
            Match m = matchesByCode.get(c.matchCode());
            String teamsStr = m != null
                    ? teamNames.getOrDefault(m.getTeamAId(), "TBD") + " vs " + teamNames.getOrDefault(m.getTeamBId(), "TBD")
                    : "";
            sb.append("- ").append(c.matchCode()).append(" (").append(teamsStr).append("): ")
                    .append(c.reasonCode()).append(" - ").append(c.detail()).append("\n");
        }
        sb.append("Các khung giờ gợi ý đã kiểm chứng hợp lệ (").append(suggestions.size()).append("):\n");
        for (ConflictSuggestionDto s : suggestions) {
            sb.append("- ").append(s.matchCode()).append(" -> ").append(s.scheduledDate())
                    .append(" ").append(s.scheduledStartTime()).append("-").append(s.scheduledEndTime())
                    .append(" tại ").append(s.venueName()).append("\n");
        }
        return sb.toString();
    }

    private String buildDeterministicExplanation(
            Tournament t,
            List<ConflictInputItem> conflicts,
            List<ConflictSuggestionDto> suggestions) {
        StringBuilder sb = new StringBuilder();
        sb.append("Có ").append(conflicts.size())
                .append(" trận chưa thể xếp tự động trong khung giờ ")
                .append(t.getTimeWindowStart()).append("–").append(t.getTimeWindowEnd())
                .append(" với yêu cầu nghỉ tối thiểu ").append(t.getMinRestMinutes())
                .append(" phút và tối đa ").append(t.getMaxMatchesPerDay()).append(" trận/đội/ngày. ");
        if (!suggestions.isEmpty()) {
            sb.append("Hệ thống đã tìm thấy ").append(suggestions.size())
                    .append(" phương án dời lịch hợp lệ bên dưới (chỉ áp dụng khi bạn bấm chọn).");
        } else {
            sb.append("Khuyến nghị: bổ sung thêm sân thi đấu hoặc mở rộng khung giờ/ngày thi đấu của giải.");
        }
        return sb.toString();
    }
}
