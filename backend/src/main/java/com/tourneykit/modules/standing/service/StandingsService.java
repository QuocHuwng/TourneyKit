package com.tourneykit.modules.standing.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.match.repository.MatchResultRepository;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.standing.dto.StandingsDtos.GroupStandingDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.RankingRuleDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.StandingRowDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.TournamentStandingsResponse;
import com.tourneykit.modules.standing.entity.RankingRule;
import com.tourneykit.modules.standing.repository.RankingRuleRepository;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class StandingsService {

    private static final List<String> DEFAULT_TIE_BREAKERS =
            List.of("POINTS", "GOAL_DIFF", "GOALS_FOR", "HEAD_TO_HEAD");

    private final TournamentEventRepository eventRepository;
    private final TournamentGroupRepository groupRepository;
    private final StageRepository stageRepository;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final MatchResultRepository matchResultRepository;
    private final RankingRuleRepository rankingRuleRepository;
    private final StandingsCalculator standingsCalculator;
    private final TournamentAccessGuard accessGuard;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public TournamentStandingsResponse getStandings(
            Long tournamentId,
            Long eventId,
            Long groupId,
            String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        TournamentEvent selectedEvent = null;
        if (eventId != null) {
            selectedEvent = eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Nội dung thi đấu không thuộc giải đấu này"));
        }

        RankingRuleDto ruleDto = loadRankingRule(tournamentId);

        Map<Long, String> eventNames = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentEvent::getId, TournamentEvent::getName, (a, b) -> a));

        List<TournamentGroup> groups = eventId != null
                ? groupRepository.findByTournamentIdAndEventIdOrderByDisplayOrderAscIdAsc(tournamentId, eventId)
                : groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId);

        if (groupId != null) {
            groups = groups.stream()
                    .filter(g -> g.getId().equals(groupId))
                    .toList();
            if (groups.isEmpty()) {
                throw new AppException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy bảng đấu thuộc giải đấu/nội dung này");
            }
        }

        // Load all non-knockout stages (GROUP / ROUND_ROBIN) so knockout matches don't pollute group tables
        Set<Long> standingsStageIds = stageRepository.findByTournamentIdOrderByStageOrderAscIdAsc(tournamentId)
                .stream()
                .filter(s -> !"KNOCKOUT".equalsIgnoreCase(s.getStageType()))
                .map(Stage::getId)
                .collect(Collectors.toSet());

        List<Match> scopedMatches = (eventId != null
                ? matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                        tournamentId, eventId)
                : matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId))
                .stream()
                .filter(m -> standingsStageIds.contains(m.getStageId()))
                .toList();

        List<Long> matchIds = scopedMatches.stream().map(Match::getId).toList();
        Map<Long, MatchResult> resultsByMatchId = matchIds.isEmpty()
                ? Map.of()
                : matchResultRepository.findByMatchIdIn(matchIds).stream()
                        .collect(Collectors.toMap(MatchResult::getMatchId, r -> r, (a, b) -> a));

        List<Team> allApprovedTeams = (eventId != null
                ? teamRepository.findByTournamentIdAndEventIdOrderByCreatedAtDesc(tournamentId, eventId)
                : teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId))
                .stream()
                .filter(t -> "APPROVED".equalsIgnoreCase(t.getRegistrationStatus()))
                .toList();

        List<GroupStandingDto> groupStandings = new ArrayList<>();

        if (!groups.isEmpty()) {
            boolean singleGroup = groups.size() == 1;
            for (TournamentGroup g : groups) {
                List<Team> groupTeams = allApprovedTeams.stream()
                        .filter(t -> g.getId().equals(t.getGroupId()))
                        .toList();
                List<Match> groupMatches = scopedMatches.stream()
                        .filter(m -> g.getId().equals(m.getGroupId())
                                || (m.getGroupId() == null && singleGroup))
                        .toList();
                List<StandingRowDto> rows = standingsCalculator.calculate(
                        groupTeams, groupMatches, resultsByMatchId, ruleDto);
                groupStandings.add(new GroupStandingDto(
                        g.getId(),
                        g.getName(),
                        g.getEventId(),
                        g.getEventId() != null ? eventNames.get(g.getEventId()) : null,
                        rows
                ));
            }
        } else if (groupId == null && !scopedMatches.isEmpty()) {
            // Pure ROUND_ROBIN without explicit group rows
            List<Team> eventTeams = allApprovedTeams.stream()
                    .filter(t -> eventId == null || Objects.equals(t.getEventId(), eventId))
                    .toList();
            List<StandingRowDto> rows = standingsCalculator.calculate(
                    eventTeams, scopedMatches, resultsByMatchId, ruleDto);
            groupStandings.add(new GroupStandingDto(
                    null,
                    "Bảng xếp hạng vòng tròn",
                    eventId,
                    selectedEvent != null ? selectedEvent.getName() : null,
                    rows
            ));
        }

        return new TournamentStandingsResponse(
                tournamentId,
                eventId,
                selectedEvent != null ? selectedEvent.getName() : null,
                groupId,
                ruleDto,
                groupStandings
        );
    }

    private RankingRuleDto loadRankingRule(Long tournamentId) {
        RankingRule rule = rankingRuleRepository.findByTournamentId(tournamentId).orElse(null);
        if (rule == null) {
            return new RankingRuleDto(3, 1, 0, DEFAULT_TIE_BREAKERS);
        }
        List<String> order = parseTieBreakers(rule.getTieBreakerOrderJson());
        return new RankingRuleDto(
                rule.getPointsWin(),
                rule.getPointsDraw(),
                rule.getPointsLoss(),
                order
        );
    }

    private List<String> parseTieBreakers(String json) {
        if (json == null || json.isBlank()) return DEFAULT_TIE_BREAKERS;
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<List<String>>() {});
            return list.isEmpty() ? DEFAULT_TIE_BREAKERS : list;
        } catch (Exception e) {
            return DEFAULT_TIE_BREAKERS;
        }
    }
}
