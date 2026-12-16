package com.tourneykit.modules.match.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchResultRequest;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchResultResponse;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchWithResultDto;
import com.tourneykit.modules.match.dto.MatchResultDtos.SetScoreDto;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.match.repository.MatchResultRepository;
import com.tourneykit.modules.match.service.MatchResultEvaluator.EvaluationOutcome;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportRepository;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchResultService {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_PENDING = "PENDING";

    private final TournamentRepository tournamentRepository;
    private final SportRepository sportRepository;
    private final TournamentEventRepository eventRepository;
    private final StageRepository stageRepository;
    private final TournamentGroupRepository groupRepository;
    private final TeamRepository teamRepository;
    private final VenueRepository venueRepository;
    private final MatchRepository matchRepository;
    private final MatchResultRepository matchResultRepository;
    private final MatchResultEvaluator evaluator;
    private final TournamentAccessGuard accessGuard;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public MatchResultResponse submitResult(
            Long tournamentId,
            Long matchId,
            MatchResultRequest req,
            String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        Tournament tournament = tournamentRepository.findByIdForUpdate(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        Match match = loadEligibleMatchForWrite(tournamentId, matchId);

        if (matchResultRepository.findByMatchId(matchId).isPresent()) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Trận đấu " + match.getMatchCode()
                            + " đã có kết quả. Vui lòng dùng API cập nhật (PUT) nếu kết quả chưa xác nhận.");
        }

        Stage stage = stageRepository.findById(match.getStageId()).orElse(null);
        String sportCode = resolveSportCode(tournament);

        EvaluationOutcome outcome = evaluator.evaluate(
                match.getTeamAId(),
                match.getTeamBId(),
                req.scoreA(),
                req.scoreB(),
                req.penaltyScoreA(),
                req.penaltyScoreB(),
                req.setScores(),
                req.outcomeType(),
                req.winnerTeamId(),
                stage != null ? stage.getStageType() : null,
                sportCode
        );

        MatchResult saved = matchResultRepository.saveAndFlush(MatchResult.builder()
                .matchId(match.getId())
                .scoreA(outcome.scoreA())
                .scoreB(outcome.scoreB())
                .penaltyScoreA(outcome.penaltyScoreA())
                .penaltyScoreB(outcome.penaltyScoreB())
                .setScoresJson(serializeSets(req.setScores()))
                .winnerTeamId(outcome.winnerTeamId())
                .outcomeType(outcome.outcomeType())
                .resultStatus(STATUS_DRAFT)
                .note(req.note() != null ? req.note().trim() : null)
                .recordedBy(actor.getId())
                .build());

        auditService.record(
                tournamentId,
                actor,
                "RESULT_SUBMITTED: match=" + match.getMatchCode()
                        + ", score=" + saved.getScoreA() + "-" + saved.getScoreB(),
                "MATCH",
                String.valueOf(match.getId()),
                "INFO"
        );

        Map<Long, String> teamNames = loadTeamNames(tournamentId);
        return toResultResponse(match, stage, saved, teamNames, null, null, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public MatchResultResponse updateDraftResult(
            Long tournamentId,
            Long matchId,
            MatchResultRequest req,
            String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        Tournament tournament = tournamentRepository.findByIdForUpdate(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        Match match = loadEligibleMatchForWrite(tournamentId, matchId);

        MatchResult existing = matchResultRepository.findByMatchId(matchId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Chưa có kết quả nháp nào cho trận " + match.getMatchCode()
                                + ". Vui lòng gọi POST để nhập kết quả trước."));

        if (STATUS_CONFIRMED.equalsIgnoreCase(existing.getResultStatus())) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Kết quả trận " + match.getMatchCode() + " đã được xác nhận, không thể chỉnh sửa.");
        }

        Stage stage = stageRepository.findById(match.getStageId()).orElse(null);
        String sportCode = resolveSportCode(tournament);

        EvaluationOutcome outcome = evaluator.evaluate(
                match.getTeamAId(),
                match.getTeamBId(),
                req.scoreA(),
                req.scoreB(),
                req.penaltyScoreA(),
                req.penaltyScoreB(),
                req.setScores(),
                req.outcomeType(),
                req.winnerTeamId(),
                stage != null ? stage.getStageType() : null,
                sportCode
        );

        existing.setScoreA(outcome.scoreA());
        existing.setScoreB(outcome.scoreB());
        existing.setPenaltyScoreA(outcome.penaltyScoreA());
        existing.setPenaltyScoreB(outcome.penaltyScoreB());
        existing.setSetScoresJson(serializeSets(req.setScores()));
        existing.setWinnerTeamId(outcome.winnerTeamId());
        existing.setOutcomeType(outcome.outcomeType());
        existing.setNote(req.note() != null ? req.note().trim() : null);
        existing.setRecordedBy(actor.getId());

        MatchResult saved = matchResultRepository.saveAndFlush(existing);

        auditService.record(
                tournamentId,
                actor,
                "RESULT_UPDATED: match=" + match.getMatchCode()
                        + ", score=" + saved.getScoreA() + "-" + saved.getScoreB(),
                "MATCH",
                String.valueOf(match.getId()),
                "INFO"
        );

        Map<Long, String> teamNames = loadTeamNames(tournamentId);
        return toResultResponse(match, stage, saved, teamNames, null, null, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public MatchResultResponse confirmResult(
            Long tournamentId,
            Long matchId,
            String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        // Lock tournament row to serialize concurrent confirmations and bracket updates
        Tournament tournament = tournamentRepository.findByIdForUpdate(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        Match match = matchRepository.findByIdAndTournamentId(matchId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy trận đấu thuộc giải đấu này"));

        if (match.isBye() || "BYE".equalsIgnoreCase(match.getStatus())) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Trận BYE (" + match.getMatchCode() + ") không cần xác nhận kết quả");
        }
        if (match.getTeamAId() == null || match.getTeamBId() == null) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Trận đấu " + match.getMatchCode() + " chưa xác định đủ hai đội thi đấu");
        }

        MatchResult result = matchResultRepository.findByMatchId(matchId)
                .orElseThrow(() -> new AppException(ErrorCode.BAD_REQUEST,
                        "Chưa có kết quả cho trận " + match.getMatchCode() + ". Vui lòng nhập kết quả trước khi xác nhận."));

        if (STATUS_CONFIRMED.equalsIgnoreCase(result.getResultStatus())
                || "COMPLETED".equalsIgnoreCase(match.getStatus())) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Kết quả trận " + match.getMatchCode() + " đã được xác nhận trước đó, không thể xác nhận lại.");
        }

        Stage stage = stageRepository.findById(match.getStageId()).orElse(null);
        String sportCode = resolveSportCode(tournament);

        // Re-validate draft before confirming to ensure no invalid data can be locked in
        EvaluationOutcome outcome = evaluator.evaluate(
                match.getTeamAId(),
                match.getTeamBId(),
                result.getScoreA(),
                result.getScoreB(),
                result.getPenaltyScoreA(),
                result.getPenaltyScoreB(),
                deserializeSets(result.getSetScoresJson()),
                result.getOutcomeType(),
                result.getWinnerTeamId(),
                stage != null ? stage.getStageType() : null,
                sportCode
        );

        result.setWinnerTeamId(outcome.winnerTeamId());
        result.setResultStatus(STATUS_CONFIRMED);
        result.setConfirmedBy(actor.getId());
        result.setConfirmedAt(Instant.now());
        matchResultRepository.saveAndFlush(result);

        match.setStatus("COMPLETED");
        matchRepository.saveAndFlush(match);

        // Knockout Advancement within the SAME transaction (atomic with result confirmation)
        Long advancedToMatchId = null;
        String advancedToMatchCode = null;
        String advancedSlot = null;

        if (match.getNextMatchId() != null) {
            if (outcome.winnerTeamId() == null) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Trận Knock-out " + match.getMatchCode() + " phải có đội thắng để đi tiếp vòng sau");
            }
            Match nextMatch = matchRepository.findByIdAndTournamentId(match.getNextMatchId(), tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.CONFLICT,
                            "Không tìm thấy trận vòng tiếp theo (#" + match.getNextMatchId()
                                    + ") trong cùng giải đấu để cập nhật nhánh đấu"));

            if ("COMPLETED".equalsIgnoreCase(nextMatch.getStatus())
                    || "IN_PROGRESS".equalsIgnoreCase(nextMatch.getStatus())) {
                throw new AppException(ErrorCode.CONFLICT,
                        "Trận vòng tiếp theo (" + nextMatch.getMatchCode()
                                + ") đã bắt đầu hoặc hoàn thành, không thể thay đổi nhánh đấu");
            }

            String slot = evaluator.normalizeNextSlot(match.getNextMatchSlot());
            if (slot == null) {
                throw new AppException(ErrorCode.CONFLICT,
                        "Cấu hình slot vòng tiếp theo không hợp lệ cho trận " + match.getMatchCode());
            }

            Long winnerId = outcome.winnerTeamId();
            if ("TEAM_A".equals(slot)) {
                if (nextMatch.getTeamAId() != null && !nextMatch.getTeamAId().equals(winnerId)) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Slot A của trận " + nextMatch.getMatchCode() + " đã có đội khác chiếm chỗ");
                }
                if (winnerId.equals(nextMatch.getTeamBId())) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Đội thắng đã có mặt ở slot B của trận " + nextMatch.getMatchCode() + ", không thể đưa trùng");
                }
                nextMatch.setTeamAId(winnerId);
            } else {
                if (nextMatch.getTeamBId() != null && !nextMatch.getTeamBId().equals(winnerId)) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Slot B của trận " + nextMatch.getMatchCode() + " đã có đội khác chiếm chỗ");
                }
                if (winnerId.equals(nextMatch.getTeamAId())) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Đội thắng đã có mặt ở slot A của trận " + nextMatch.getMatchCode() + ", không thể đưa trùng");
                }
                nextMatch.setTeamBId(winnerId);
            }

            matchRepository.saveAndFlush(nextMatch);
            advancedToMatchId = nextMatch.getId();
            advancedToMatchCode = nextMatch.getMatchCode();
            advancedSlot = slot;
        }

        auditService.record(
                tournamentId,
                actor,
                "RESULT_CONFIRMED: match=" + match.getMatchCode()
                        + ", score=" + result.getScoreA() + "-" + result.getScoreB()
                        + (advancedToMatchCode != null ? ", advanced=" + advancedToMatchCode + ":" + advancedSlot : ""),
                "MATCH",
                String.valueOf(match.getId()),
                "INFO"
        );

        Map<Long, String> teamNames = loadTeamNames(tournamentId);
        return toResultResponse(match, stage, result, teamNames, advancedToMatchId, advancedToMatchCode, advancedSlot);
    }

    @Transactional(readOnly = true)
    public MatchResultResponse getMatchResult(Long tournamentId, Long matchId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        Match match = matchRepository.findByIdAndTournamentId(matchId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy trận đấu thuộc giải đấu này"));
        Stage stage = stageRepository.findById(match.getStageId()).orElse(null);
        MatchResult result = matchResultRepository.findByMatchId(matchId).orElse(null);
        Map<Long, String> teamNames = loadTeamNames(tournamentId);

        return toResultResponse(match, stage, result, teamNames, null, null, null);
    }

    @Transactional(readOnly = true)
    public List<MatchWithResultDto> listMatchesWithResults(Long tournamentId, Long eventId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        if (eventId != null) {
            eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Nội dung thi đấu không thuộc giải đấu này"));
        }

        List<Match> matches = eventId != null
                ? matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                        tournamentId, eventId)
                : matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId);

        List<Long> matchIds = matches.stream().map(Match::getId).toList();
        Map<Long, MatchResult> resultByMatchId = matchIds.isEmpty()
                ? Map.of()
                : matchResultRepository.findByMatchIdIn(matchIds).stream()
                        .collect(Collectors.toMap(MatchResult::getMatchId, r -> r, (a, b) -> a));

        Map<Long, String> eventNames = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentEvent::getId, TournamentEvent::getName, (a, b) -> a));
        Map<Long, Stage> stages = stageRepository.findByTournamentIdOrderByStageOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Stage::getId, s -> s, (a, b) -> a));
        Map<Long, String> groupNames = groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName, (a, b) -> a));
        Map<Long, String> teamNames = loadTeamNames(tournamentId);
        Map<Long, String> venueNames = venueRepository.findByTournamentIdOrderByIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Venue::getId, Venue::getName, (a, b) -> a));

        return matches.stream()
                .map(m -> {
                    Stage st = stages.get(m.getStageId());
                    MatchResult r = resultByMatchId.get(m.getId());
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
                            r != null ? r.getResultStatus() : STATUS_PENDING,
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

    private Match loadEligibleMatchForWrite(Long tournamentId, Long matchId) {
        Match match = matchRepository.findByIdAndTournamentId(matchId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                        "Không tìm thấy trận đấu thuộc giải đấu này"));

        if (match.isBye() || "BYE".equalsIgnoreCase(match.getStatus())) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Không thể nhập kết quả cho trận BYE (" + match.getMatchCode() + ")");
        }
        if ("COMPLETED".equalsIgnoreCase(match.getStatus())) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Trận đấu " + match.getMatchCode() + " đã hoàn thành và xác nhận kết quả");
        }
        if (match.getTeamAId() == null || match.getTeamBId() == null) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Trận đấu " + match.getMatchCode() + " chưa xác định đủ hai đội thi đấu");
        }
        return match;
    }

    private String resolveSportCode(Tournament tournament) {
        if (tournament.getSportId() != null) {
            return sportRepository.findById(tournament.getSportId())
                    .map(Sport::getCode)
                    .orElse(tournament.getSport());
        }
        return tournament.getSport();
    }

    private Map<Long, String> loadTeamNames(Long tournamentId) {
        return teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));
    }

    private String teamName(Map<Long, String> teamNames, Long teamId) {
        if (teamId == null) return "Chưa xác định";
        return teamNames.getOrDefault(teamId, "Đội #" + teamId);
    }

    private String serializeSets(List<SetScoreDto> sets) {
        if (sets == null || sets.isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(sets);
        } catch (Exception e) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Không thể mã hóa dữ liệu điểm từng set");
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

    private MatchResultResponse toResultResponse(
            Match match,
            Stage stage,
            MatchResult result,
            Map<Long, String> teamNames,
            Long advancedToMatchId,
            String advancedToMatchCode,
            String advancedSlot) {
        return new MatchResultResponse(
                result != null ? result.getId() : null,
                match.getId(),
                match.getMatchCode(),
                match.getTournamentId(),
                match.getEventId(),
                match.getStageId(),
                stage != null ? stage.getStageType() : null,
                match.getStatus(),
                result != null ? result.getResultStatus() : STATUS_PENDING,
                match.getTeamAId(),
                teamName(teamNames, match.getTeamAId()),
                match.getTeamBId(),
                teamName(teamNames, match.getTeamBId()),
                result != null ? result.getScoreA() : null,
                result != null ? result.getScoreB() : null,
                result != null ? result.getPenaltyScoreA() : null,
                result != null ? result.getPenaltyScoreB() : null,
                result != null ? deserializeSets(result.getSetScoresJson()) : List.of(),
                result != null ? result.getWinnerTeamId() : null,
                result != null && result.getWinnerTeamId() != null ? teamName(teamNames, result.getWinnerTeamId()) : null,
                result != null ? result.getOutcomeType() : null,
                result != null ? result.getNote() : null,
                result != null ? result.getRecordedBy() : null,
                result != null ? result.getRecordedAt() : null,
                result != null ? result.getConfirmedBy() : null,
                result != null ? result.getConfirmedAt() : null,
                advancedToMatchId,
                advancedToMatchCode,
                advancedSlot
        );
    }
}
