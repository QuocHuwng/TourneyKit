package com.tourneykit.modules.tournament.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchWithResultDto;
import com.tourneykit.modules.match.dto.MatchResultDtos.SetScoreDto;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.match.repository.MatchResultRepository;
import com.tourneykit.modules.match.service.MatchResultService;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.standing.dto.StandingsDtos.GroupStandingDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.RankingRuleDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.StandingRowDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.TournamentStandingsResponse;
import com.tourneykit.modules.standing.entity.RankingRule;
import com.tourneykit.modules.standing.repository.RankingRuleRepository;
import com.tourneykit.modules.standing.service.StandingsCalculator;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only public spectator view service for /api/public/tournaments/{code}/...
 * Exposes ONLY published tournament data, APPROVED teams (without PII),
 * and CONFIRMED match results (never unconfirmed DRAFT scores).
 */
@Service
@RequiredArgsConstructor
public class PublicTournamentViewService {

    private static final List<String> DEFAULT_TIE_BREAKERS =
            List.of("POINTS", "GOAL_DIFF", "GOALS_FOR", "HEAD_TO_HEAD");

    private final TournamentRepository tournamentRepository;
    private final TournamentEventRepository eventRepository;
    private final StageRepository stageRepository;
    private final TournamentGroupRepository groupRepository;
    private final TeamRepository teamRepository;
    private final VenueRepository venueRepository;
    private final MatchRepository matchRepository;
    private final MatchResultRepository matchResultRepository;
    private final RankingRuleRepository rankingRuleRepository;
    private final StandingsCalculator standingsCalculator;
    private final ObjectMapper objectMapper;

    public record PublicEventSummaryDto(
            Long id,
            String eventCode,
            String name,
            String participationType
    ) {}

    public record PublicTeamSummaryDto(
            Long teamId,
            String name,
            Long eventId,
            Long groupId,
            String groupName,
            Integer seedNumber
    ) {}

    @Transactional(readOnly = true)
    public List<PublicEventSummaryDto> listPublicEvents(String code) {
        Tournament t = requirePublishedTournament(code);
        return eventRepository.findByTournamentIdAndActiveTrueOrderByDisplayOrderAscIdAsc(t.getId())
                .stream()
                .map(e -> new PublicEventSummaryDto(
                        e.getId(),
                        e.getEventCode(),
                        e.getName(),
                        e.getParticipationType().name()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PublicTeamSummaryDto> listPublicApprovedTeams(String code, Long eventId) {
        Tournament t = requirePublishedTournament(code);
        validateEventScope(t.getId(), eventId);

        Map<Long, String> groupNames = groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t.getId())
                .stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName, (a, b) -> a));

        List<Team> teams = eventId != null
                ? teamRepository.findByTournamentIdAndEventIdOrderByCreatedAtDesc(t.getId(), eventId)
                : teamRepository.findByTournamentIdOrderByCreatedAtDesc(t.getId());

        return teams.stream()
                .filter(team -> "APPROVED".equalsIgnoreCase(team.getRegistrationStatus()))
                .map(team -> new PublicTeamSummaryDto(
                        team.getId(),
                        team.getName(),
                        team.getEventId(),
                        team.getGroupId(),
                        team.getGroupId() != null ? groupNames.get(team.getGroupId()) : null,
                        team.getSeedNumber()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MatchWithResultDto> listPublicMatches(String code, Long eventId) {
        Tournament t = requirePublishedTournament(code);
        validateEventScope(t.getId(), eventId);

        List<Match> matches = eventId != null
                ? matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                        t.getId(), eventId)
                : matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(t.getId());

        List<Long> matchIds = matches.stream().map(Match::getId).toList();
        Map<Long, MatchResult> confirmedResults = matchIds.isEmpty()
                ? Map.of()
                : matchResultRepository.findByMatchIdIn(matchIds).stream()
                        .filter(r -> MatchResultService.STATUS_CONFIRMED.equalsIgnoreCase(r.getResultStatus()))
                        .collect(Collectors.toMap(MatchResult::getMatchId, r -> r, (a, b) -> a));

        Map<Long, String> eventNames = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t.getId())
                .stream()
                .collect(Collectors.toMap(TournamentEvent::getId, TournamentEvent::getName, (a, b) -> a));
        Map<Long, Stage> stages = stageRepository.findByTournamentIdOrderByStageOrderAscIdAsc(t.getId())
                .stream()
                .collect(Collectors.toMap(Stage::getId, s -> s, (a, b) -> a));
        Map<Long, String> groupNames = groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t.getId())
                .stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName, (a, b) -> a));
        Map<Long, String> teamNames = teamRepository.findByTournamentIdOrderByCreatedAtDesc(t.getId())
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));
        Map<Long, String> venueNames = venueRepository.findByTournamentIdOrderByIdAsc(t.getId())
                .stream()
                .collect(Collectors.toMap(Venue::getId, Venue::getName, (a, b) -> a));

        return matches.stream()
                .map(m -> {
                    Stage st = stages.get(m.getStageId());
                    MatchResult r = confirmedResults.get(m.getId());
                    return new MatchWithResultDto(
                            m.getId(),
                            m.getMatchCode(),
                            m.getEventId(),
                            m.getEventId() != null ? eventNames.get(m.getEventId()) : null,
                            m.getStageId(),
                            st != null ? st.getStageType() : null,
                            st != null ? st.getName() : null,
                            m.getGroupId(),
                            m.getGroupId() != null ? groupNames.get(m.getGroupId()) : null,
                            m.getRoundNumber(),
                            m.getMatchOrder(),
                            m.getTeamAId(),
                            teamName(teamNames, m.getTeamAId()),
                            m.getTeamBId(),
                            teamName(teamNames, m.getTeamBId()),
                            m.getVenueId(),
                            m.getVenueId() != null ? venueNames.get(m.getVenueId()) : null,
                            m.getScheduledDate(),
                            m.getScheduledStartTime(),
                            m.getScheduledEndTime(),
                            m.getStatus(),
                            m.isBye(),
                            m.getNextMatchId(),
                            m.getNextMatchSlot(),
                            r != null ? MatchResultService.STATUS_CONFIRMED : MatchResultService.STATUS_PENDING,
                            r != null ? r.getScoreA() : null,
                            r != null ? r.getScoreB() : null,
                            r != null ? r.getPenaltyScoreA() : null,
                            r != null ? r.getPenaltyScoreB() : null,
                            r != null ? deserializeSets(r.getSetScoresJson()) : List.of(),
                            r != null ? r.getWinnerTeamId() : null,
                            r != null && r.getWinnerTeamId() != null ? teamName(teamNames, r.getWinnerTeamId()) : null,
                            r != null ? r.getOutcomeType() : null,
                            r != null ? r.getNote() : null,
                            r != null ? r.getConfirmedAt() : null
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public TournamentStandingsResponse getPublicStandings(String code, Long eventId, Long groupId) {
        Tournament t = requirePublishedTournament(code);
        TournamentEvent selectedEvent = validateEventScope(t.getId(), eventId);

        RankingRuleDto ruleDto = loadRankingRule(t.getId());
        Map<Long, String> eventNames = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t.getId())
                .stream()
                .collect(Collectors.toMap(TournamentEvent::getId, TournamentEvent::getName, (a, b) -> a));

        List<TournamentGroup> groups = eventId != null
                ? groupRepository.findByTournamentIdAndEventIdOrderByDisplayOrderAscIdAsc(t.getId(), eventId)
                : groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t.getId());

        if (groupId != null) {
            groups = groups.stream().filter(g -> g.getId().equals(groupId)).toList();
            if (groups.isEmpty()) {
                throw new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy bảng đấu");
            }
        }

        Set<Long> standingsStageIds = stageRepository.findByTournamentIdOrderByStageOrderAscIdAsc(t.getId())
                .stream()
                .filter(s -> !"KNOCKOUT".equalsIgnoreCase(s.getStageType()))
                .map(Stage::getId)
                .collect(Collectors.toSet());

        List<Match> scopedMatches = (eventId != null
                ? matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                        t.getId(), eventId)
                : matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(t.getId()))
                .stream()
                .filter(m -> standingsStageIds.contains(m.getStageId()))
                .toList();

        List<Long> matchIds = scopedMatches.stream().map(Match::getId).toList();
        Map<Long, MatchResult> resultsByMatchId = matchIds.isEmpty()
                ? Map.of()
                : matchResultRepository.findByMatchIdIn(matchIds).stream()
                        .collect(Collectors.toMap(MatchResult::getMatchId, r -> r, (a, b) -> a));

        List<Team> approvedTeams = (eventId != null
                ? teamRepository.findByTournamentIdAndEventIdOrderByCreatedAtDesc(t.getId(), eventId)
                : teamRepository.findByTournamentIdOrderByCreatedAtDesc(t.getId()))
                .stream()
                .filter(team -> "APPROVED".equalsIgnoreCase(team.getRegistrationStatus()))
                .toList();

        List<GroupStandingDto> groupStandings = new ArrayList<>();
        if (!groups.isEmpty()) {
            boolean singleGroup = groups.size() == 1;
            for (TournamentGroup g : groups) {
                List<Team> groupTeams = approvedTeams.stream()
                        .filter(team -> g.getId().equals(team.getGroupId()))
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
            List<Team> eventTeams = approvedTeams.stream()
                    .filter(team -> eventId == null || Objects.equals(team.getEventId(), eventId))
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
                t.getId(),
                eventId,
                selectedEvent != null ? selectedEvent.getName() : null,
                groupId,
                ruleDto,
                groupStandings
        );
    }

    private Tournament requirePublishedTournament(String code) {
        Tournament t = tournamentRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));
        if ("DRAFT".equalsIgnoreCase(t.getStatus())) {
            throw new AppException(ErrorCode.NOT_FOUND, "Giải đấu chưa được công bố");
        }
        return t;
    }

    private TournamentEvent validateEventScope(Long tournamentId, Long eventId) {
        if (eventId == null) return null;
        return eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Nội dung thi đấu không thuộc giải đấu này"));
    }

    private String teamName(Map<Long, String> teamNames, Long teamId) {
        if (teamId == null) return "Chưa xác định";
        return teamNames.getOrDefault(teamId, "Đội #" + teamId);
    }

    private RankingRuleDto loadRankingRule(Long tournamentId) {
        RankingRule rule = rankingRuleRepository.findByTournamentId(tournamentId).orElse(null);
        if (rule == null) return new RankingRuleDto(3, 1, 0, DEFAULT_TIE_BREAKERS);
        try {
            List<String> order = objectMapper.readValue(
                    rule.getTieBreakerOrderJson(), new TypeReference<List<String>>() {});
            return new RankingRuleDto(
                    rule.getPointsWin(), rule.getPointsDraw(), rule.getPointsLoss(),
                    order.isEmpty() ? DEFAULT_TIE_BREAKERS : order);
        } catch (Exception e) {
            return new RankingRuleDto(rule.getPointsWin(), rule.getPointsDraw(), rule.getPointsLoss(), DEFAULT_TIE_BREAKERS);
        }
    }

    private List<SetScoreDto> deserializeSets(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<SetScoreDto>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
