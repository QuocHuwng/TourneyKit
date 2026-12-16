package com.tourneykit.modules.draw.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.draw.dto.DrawDtos.DrawGroupDto;
import com.tourneykit.modules.draw.dto.DrawDtos.DrawHistoryResponse;
import com.tourneykit.modules.draw.dto.DrawDtos.DrawRevealStepDto;
import com.tourneykit.modules.draw.dto.DrawDtos.DrawTeamDto;
import com.tourneykit.modules.draw.dto.DrawDtos.ExecuteDrawRequest;
import com.tourneykit.modules.draw.dto.DrawDtos.ExecuteDrawResponse;
import com.tourneykit.modules.draw.dto.DrawDtos.MatchDto;
import com.tourneykit.modules.draw.dto.DrawDtos.StageDto;
import com.tourneykit.modules.draw.engine.DrawGroupResult;
import com.tourneykit.modules.draw.engine.DrawResult;
import com.tourneykit.modules.draw.engine.DrawTeamInput;
import com.tourneykit.modules.draw.engine.SeededDrawEngine;
import com.tourneykit.modules.draw.entity.DrawHistory;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.draw.repository.DrawHistoryRepository;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.generator.GeneratedMatch;
import com.tourneykit.modules.match.generator.MatchGenerator;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.sport.service.SportCatalogService;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DrawAndMatchService {

    public static final String ALGORITHM_VERSION = "SeededDrawEngine-v1/MatchGenerator-v1";

    private final TournamentRepository tournamentRepository;
    private final TournamentEventRepository eventRepository;
    private final TeamRepository teamRepository;
    private final StageRepository stageRepository;
    private final TournamentGroupRepository groupRepository;
    private final MatchRepository matchRepository;
    private final DrawHistoryRepository drawHistoryRepository;
    private final SeededDrawEngine seededDrawEngine;
    private final MatchGenerator matchGenerator;
    private final SportCatalogService sportCatalogService;
    private final TournamentAccessGuard accessGuard;
    private final AuditService auditService;

    public List<DrawTeamDto> listApprovedCandidates(Long tournamentId, Long eventId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        validateEventBelongsToTournament(tournamentId, eventId);
        List<Team> approved = loadApprovedTeams(tournamentId, eventId);
        Map<Long, String> groupNames = groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName, (a, b) -> a));

        return approved.stream()
                .map(t -> new DrawTeamDto(
                        t.getId(),
                        t.getName(),
                        t.getSeedNumber(),
                        t.getGroupId(),
                        t.getGroupId() != null ? groupNames.get(t.getGroupId()) : null))
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public ExecuteDrawResponse executeDraw(Long tournamentId, ExecuteDrawRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        // Lock target scope (event row if eventId provided, else tournament row) to serialize concurrent draws
        Tournament tournament = tournamentRepository.findByIdForUpdate(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        if (tournament.isLocked() || "COMPLETED".equalsIgnoreCase(tournament.getStatus())) {
            throw new AppException(ErrorCode.TOURNAMENT_LOCKED,
                    "Giải đấu đã khóa hoặc đã kết thúc, không thể thực hiện bốc thăm");
        }

        Long eventId = req.eventId();
        TournamentEvent event = null;
        if (eventId != null) {
            event = eventRepository.findAllByTournamentIdAndIdInForUpdate(tournamentId, List.of(eventId))
                    .stream().findFirst()
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Nội dung thi đấu không thuộc giải đấu này"));
        }

        // Forbid re-draw if any match in this event already has completed results
        boolean hasCompletedMatches = eventId != null
                ? matchRepository.existsByTournamentIdAndEventIdAndStatus(tournamentId, eventId, "COMPLETED")
                : matchRepository.existsByTournamentIdAndEventIdIsNullAndStatus(tournamentId, "COMPLETED");
        if (hasCompletedMatches) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Nội dung này đã có trận đấu hoàn thành kết quả, không thể bốc thăm lại");
        }

        boolean isReDraw = eventId != null
                ? matchRepository.existsByTournamentIdAndEventId(tournamentId, eventId)
                : matchRepository.existsByTournamentIdAndEventIdIsNull(tournamentId);

        String format = normalizeFormat(req.drawFormat(), tournament.getFormat());
        List<Team> approvedTeams = loadApprovedTeams(tournamentId, eventId);
        validateTeamCountAndConfig(format, approvedTeams.size(), req);

        // Validate and apply organizer-specified seeds (if provided)
        Map<Long, Team> teamById = approvedTeams.stream()
                .collect(Collectors.toMap(Team::getId, t -> t));
        Map<Long, Integer> effectiveSeeds = resolveEffectiveSeeds(approvedTeams, teamById, req.teamSeeds());

        String randomSeed = (req.randomSeed() != null && !req.randomSeed().isBlank())
                ? req.randomSeed().trim()
                : "TK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        // Clean previous draw artifacts for THIS event only (preserve draw_history!)
        if (isReDraw) {
            clearPreviousDrawForEvent(tournamentId, eventId, approvedTeams);
        }

        // Prepare canonical inputs for SeededDrawEngine
        List<DrawTeamInput> drawInputs = approvedTeams.stream()
                .sorted(Comparator.comparing(Team::getId))
                .map(t -> new DrawTeamInput(t.getId(), t.getName(), effectiveSeeds.get(t.getId())))
                .toList();

        int effectiveGroupCount = resolveGroupCount(format, approvedTeams.size(), req.groupCount());
        int qualifiersPerGroup = req.qualifiersPerGroup() != null ? req.qualifiersPerGroup() : 2;
        if ("GROUP_KNOCKOUT".equals(format)) {
            int minGroupSize = approvedTeams.size() / effectiveGroupCount;
            if (qualifiersPerGroup > minGroupSize) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Số đội đi tiếp mỗi bảng (" + qualifiersPerGroup + ") không được vượt quá số đội mỗi bảng (" + minGroupSize + ")");
            }
        }

        DrawResult drawResult = seededDrawEngine.drawGroups(drawInputs, effectiveGroupCount, randomSeed);

        // Persist Stages, TournamentGroups, and update Team.seedNumber & Team.groupId
        List<Stage> savedStages = new ArrayList<>();
        Map<String, TournamentGroup> savedGroupsByName = new LinkedHashMap<>();
        List<DrawGroupDto> groupDtos = new ArrayList<>();

        Stage primaryStage;
        Stage knockoutStage = null;

        if ("ROUND_ROBIN".equals(format)) {
            primaryStage = stageRepository.save(Stage.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .name("Vòng tròn tính điểm")
                    .stageType("ROUND_ROBIN")
                    .stageOrder(1)
                    .build());
            savedStages.add(primaryStage);
        } else if ("KNOCKOUT".equals(format)) {
            primaryStage = stageRepository.save(Stage.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .name("Vòng loại trực tiếp")
                    .stageType("KNOCKOUT")
                    .stageOrder(1)
                    .build());
            savedStages.add(primaryStage);
            knockoutStage = primaryStage;
        } else {
            primaryStage = stageRepository.save(Stage.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .name("Vòng bảng")
                    .stageType("GROUP")
                    .stageOrder(1)
                    .build());
            knockoutStage = stageRepository.save(Stage.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .name("Vòng Knock-out")
                    .stageType("KNOCKOUT")
                    .stageOrder(2)
                    .build());
            savedStages.add(primaryStage);
            savedStages.add(knockoutStage);
        }

        // Save groups & assign Team.groupId / seedNumber
        int grpOrder = 1;
        for (DrawGroupResult grp : drawResult.groups()) {
            TournamentGroup savedGrp = null;
            if ("GROUP_KNOCKOUT".equals(format) || "ROUND_ROBIN".equals(format)) {
                savedGrp = groupRepository.save(TournamentGroup.builder()
                        .tournamentId(tournamentId)
                        .eventId(eventId)
                        .stageId(primaryStage.getId())
                        .name(grp.groupName())
                        .displayOrder(grpOrder++)
                        .build());
                savedGroupsByName.put(grp.groupName(), savedGrp);
            }

            List<DrawTeamDto> grpTeamDtos = new ArrayList<>();
            for (DrawTeamInput dt : grp.teams()) {
                Team team = teamById.get(dt.teamId());
                team.setSeedNumber(dt.seedNumber());
                team.setGroupId(savedGrp != null ? savedGrp.getId() : null);
                teamRepository.save(team);
                grpTeamDtos.add(new DrawTeamDto(
                        team.getId(),
                        team.getName(),
                        team.getSeedNumber(),
                        savedGrp != null ? savedGrp.getId() : null,
                        savedGrp != null ? savedGrp.getName() : null));
            }
            groupDtos.add(new DrawGroupDto(
                    savedGrp != null ? savedGrp.getId() : null,
                    grp.groupName(),
                    savedGrp != null ? savedGrp.getDisplayOrder() : 1,
                    grpTeamDtos));
        }

        // Generate Matches using MatchGenerator (with event-scoped prefix to avoid match_code collisions!)
        String eventCodePrefix = buildMatchCodePrefix(event);
        List<GeneratedMatch> generatedMatches = generateMatchesByFormat(
                format, drawResult, qualifiersPerGroup, eventCodePrefix);

        // Pass 1: Persist all matches without nextMatchId
        Map<String, Match> persistedByCode = new LinkedHashMap<>();
        Map<String, GeneratedMatch> generatedByCode = new HashMap<>();
        List<Match> orderedMatches = new ArrayList<>();

        for (GeneratedMatch gm : generatedMatches) {
            String fullCode = applyEventPrefix(gm.matchCode(), eventCodePrefix);
            Stage targetStage = "KNOCKOUT".equals(gm.stageType()) && knockoutStage != null
                    ? knockoutStage
                    : primaryStage;
            TournamentGroup targetGroup = gm.groupName() != null
                    ? savedGroupsByName.get(gm.groupName())
                    : ("ROUND_ROBIN".equals(format) && savedGroupsByName.size() == 1
                            ? savedGroupsByName.values().iterator().next()
                            : null);

            Match saved = matchRepository.save(Match.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .stageId(targetStage.getId())
                    .groupId(targetGroup != null ? targetGroup.getId() : null)
                    .matchCode(fullCode)
                    .roundNumber(gm.roundNumber())
                    .matchOrder(gm.matchOrder())
                    .teamAId(gm.teamAId())
                    .teamBId(gm.teamBId())
                    .status(gm.isBye() ? "BYE" : "UNSCHEDULED")
                    .bye(gm.isBye())
                    .build());
            persistedByCode.put(fullCode, saved);
            generatedByCode.put(fullCode, gm);
            orderedMatches.add(saved);
        }

        // Pass 2: Link next_match_id & next_match_slot for Knockout bracket progression
        List<Match> matchesToUpdate = new ArrayList<>();
        for (Match m : orderedMatches) {
            GeneratedMatch gm = generatedByCode.get(m.getMatchCode());
            if (gm != null && gm.nextMatchCode() != null) {
                String nextFullCode = applyEventPrefix(gm.nextMatchCode(), eventCodePrefix);
                Match nextMatch = persistedByCode.get(nextFullCode);
                if (nextMatch != null) {
                    m.setNextMatchId(nextMatch.getId());
                    m.setNextMatchSlot(gm.nextMatchSlot());
                    matchesToUpdate.add(m);
                }
            }
        }
        if (!matchesToUpdate.isEmpty()) {
            matchRepository.saveAll(matchesToUpdate);
        }
        matchRepository.flush();

        // Build reveal steps & full snapshots for DrawHistory
        List<DrawRevealStepDto> revealStepDtos = drawResult.revealSteps().stream()
                .map(s -> new DrawRevealStepDto(
                        s.stepNumber(),
                        s.groupName(),
                        s.slotIndex(),
                        s.team().teamId(),
                        s.team().teamName(),
                        s.team().seedNumber()))
                .toList();

        Map<String, Object> inputSnapshot = new LinkedHashMap<>();
        inputSnapshot.put("tournamentId", tournamentId);
        inputSnapshot.put("eventId", eventId);
        inputSnapshot.put("drawFormat", format);
        inputSnapshot.put("groupCount", effectiveGroupCount);
        inputSnapshot.put("qualifiersPerGroup", "GROUP_KNOCKOUT".equals(format) ? qualifiersPerGroup : null);
        inputSnapshot.put("algorithmVersion", ALGORITHM_VERSION);
        inputSnapshot.put("teams", drawInputs.stream()
                .map(t -> Map.of(
                        "teamId", t.teamId(),
                        "teamName", t.teamName(),
                        "seedNumber", t.seedNumber() != null ? t.seedNumber() : 0))
                .toList());

        Map<String, Object> resultSnapshot = new LinkedHashMap<>();
        resultSnapshot.put("algorithmVersion", ALGORITHM_VERSION);
        resultSnapshot.put("drawFormat", format);
        resultSnapshot.put("reDraw", isReDraw);
        resultSnapshot.put("groups", groupDtos);
        resultSnapshot.put("revealSteps", revealStepDtos);
        resultSnapshot.put("stageCount", savedStages.size());
        resultSnapshot.put("matchCount", orderedMatches.size());

        DrawHistory history = drawHistoryRepository.save(DrawHistory.builder()
                .tournamentId(tournamentId)
                .eventId(eventId)
                .drawType(isReDraw ? "REDRAW" : "INITIAL_DRAW")
                .randomSeed(randomSeed)
                .inputSnapshotJson(sportCatalogService.writeJson(inputSnapshot))
                .resultSnapshotJson(sportCatalogService.writeJson(resultSnapshot))
                .drawnBy(actor.getId())
                .note(req.note() != null && !req.note().isBlank()
                        ? req.note().trim()
                        : (isReDraw ? "Bốc thăm lại (" + format + ")" : "Bốc thăm khởi tạo (" + format + ")"))
                .build());

        // Transition tournament status DRAFT / REGISTRATION -> DRAWN (locks registration)
        if ("DRAFT".equalsIgnoreCase(tournament.getStatus())
                || "REGISTRATION".equalsIgnoreCase(tournament.getStatus())) {
            tournament.setStatus("DRAWN");
            tournamentRepository.save(tournament);
        }

        auditService.record(tournamentId, actor,
                (isReDraw ? "Bốc thăm lại" : "Thực hiện bốc thăm") + " (" + format + ", seed=" + randomSeed + ")",
                "DRAW", String.valueOf(history.getId()), isReDraw ? "WARNING" : "INFO");

        Map<Long, String> stageTypeById = savedStages.stream()
                .collect(Collectors.toMap(Stage::getId, Stage::getStageType));
        Map<Long, String> groupNameById = savedGroupsByName.values().stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName));
        Map<Long, String> teamNameById = approvedTeams.stream()
                .collect(Collectors.toMap(Team::getId, Team::getName));

        List<StageDto> stageDtos = savedStages.stream().map(this::toStageDto).toList();
        List<MatchDto> matchDtos = orderedMatches.stream()
                .map(m -> toMatchDto(m, stageTypeById, groupNameById, teamNameById))
                .toList();

        return new ExecuteDrawResponse(
                history.getId(),
                tournamentId,
                eventId,
                format,
                randomSeed,
                ALGORITHM_VERSION,
                isReDraw,
                groupDtos,
                revealStepDtos,
                stageDtos,
                matchDtos,
                history.getDrawnAt()
        );
    }

    public List<DrawHistoryResponse> getDrawHistory(Long tournamentId, Long eventId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        validateEventBelongsToTournament(tournamentId, eventId);

        List<DrawHistory> list = eventId != null
                ? drawHistoryRepository.findByTournamentIdAndEventIdOrderByDrawnAtDescIdDesc(tournamentId, eventId)
                : drawHistoryRepository.findByTournamentIdOrderByDrawnAtDescIdDesc(tournamentId);

        return list.stream()
                .map(h -> new DrawHistoryResponse(
                        h.getId(),
                        h.getTournamentId(),
                        h.getEventId(),
                        h.getDrawType(),
                        h.getRandomSeed(),
                        sportCatalogService.parseJsonMap(h.getInputSnapshotJson()),
                        sportCatalogService.parseJsonMap(h.getResultSnapshotJson()),
                        h.getDrawnBy(),
                        h.getDrawnAt(),
                        h.getNote()))
                .toList();
    }

    public List<MatchDto> listMatches(Long tournamentId, Long eventId, Long stageId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        validateEventBelongsToTournament(tournamentId, eventId);

        List<Match> matches;
        if (stageId != null) {
            matches = matchRepository.findByStageIdOrderByRoundNumberAscMatchOrderAscIdAsc(stageId)
                    .stream()
                    .filter(m -> Objects.equals(m.getTournamentId(), tournamentId))
                    .filter(m -> eventId == null || Objects.equals(m.getEventId(), eventId))
                    .toList();
        } else if (eventId != null) {
            matches = matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                    tournamentId, eventId);
        } else {
            matches = matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId);
        }

        if (matches.isEmpty()) {
            return List.of();
        }

        Map<Long, String> stageTypeById = stageRepository.findByTournamentIdOrderByStageOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Stage::getId, Stage::getStageType, (a, b) -> a));
        Map<Long, String> groupNameById = groupRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .collect(Collectors.toMap(TournamentGroup::getId, TournamentGroup::getName, (a, b) -> a));
        Map<Long, String> teamNameById = teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId)
                .stream()
                .collect(Collectors.toMap(Team::getId, Team::getName, (a, b) -> a));

        return matches.stream()
                .map(m -> toMatchDto(m, stageTypeById, groupNameById, teamNameById))
                .toList();
    }

    // -------------------------------------------------------------------------
    // HELPERS
    // -------------------------------------------------------------------------
    private void validateEventBelongsToTournament(Long tournamentId, Long eventId) {
        if (eventId != null && eventRepository.findByIdAndTournamentId(eventId, tournamentId).isEmpty()) {
            throw new AppException(ErrorCode.NOT_FOUND, "Nội dung thi đấu không thuộc giải đấu này");
        }
    }

    private List<Team> loadApprovedTeams(Long tournamentId, Long eventId) {
        List<Team> candidates = eventId != null
                ? teamRepository.findByTournamentIdAndEventIdOrderByCreatedAtDesc(tournamentId, eventId)
                : teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId);
        return candidates.stream()
                .filter(t -> "APPROVED".equalsIgnoreCase(t.getRegistrationStatus()))
                .sorted(Comparator.comparing(Team::getId))
                .toList();
    }

    private String normalizeFormat(String requested, String fallback) {
        String raw = (requested != null && !requested.isBlank()) ? requested.trim().toUpperCase() : fallback.toUpperCase();
        if (!"ROUND_ROBIN".equals(raw) && !"KNOCKOUT".equals(raw) && !"GROUP_KNOCKOUT".equals(raw)) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Thể thức bốc thăm không hợp lệ (chỉ hỗ trợ ROUND_ROBIN, KNOCKOUT, GROUP_KNOCKOUT)");
        }
        return raw;
    }

    private void validateTeamCountAndConfig(String format, int teamCount, ExecuteDrawRequest req) {
        if ("GROUP_KNOCKOUT".equals(format)) {
            if (teamCount < 4) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Thể thức Chia bảng + Knock-out yêu cầu tối thiểu 4 đội đã duyệt (hiện có " + teamCount + ")");
            }
            int groups = req.groupCount() != null ? req.groupCount() : 2;
            if (groups < 2) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Thể thức Chia bảng + Knock-out yêu cầu ít nhất 2 bảng");
            }
            if (groups * 2 > teamCount) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Số bảng (" + groups + ") quá lớn so với số đội đã duyệt (" + teamCount + "); mỗi bảng cần tối thiểu 2 đội");
            }
        } else {
            if (teamCount < 2) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Cần tối thiểu 2 đội đã duyệt để bốc thăm (hiện có " + teamCount + ")");
            }
        }
    }

    private int resolveGroupCount(String format, int teamCount, Integer requestedGroupCount) {
        if ("GROUP_KNOCKOUT".equals(format)) {
            return requestedGroupCount != null ? requestedGroupCount : 2;
        }
        if ("ROUND_ROBIN".equals(format) && requestedGroupCount != null && requestedGroupCount > 1) {
            if (requestedGroupCount * 2 > teamCount) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Mỗi bảng vòng tròn cần tối thiểu 2 đội");
            }
            return requestedGroupCount;
        }
        return 1;
    }

    private Map<Long, Integer> resolveEffectiveSeeds(
            List<Team> approvedTeams, Map<Long, Team> teamById, Map<Long, Integer> requestedSeeds) {
        Map<Long, Integer> result = new HashMap<>();
        if (requestedSeeds != null) {
            Set<Integer> usedSeedNumbers = new HashSet<>();
            for (Map.Entry<Long, Integer> entry : requestedSeeds.entrySet()) {
                Long teamId = entry.getKey();
                Integer seedNo = entry.getValue();
                if (!teamById.containsKey(teamId)) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            "Đội ID=" + teamId + " không thuộc danh sách đội đã duyệt của nội dung này");
                }
                if (seedNo != null) {
                    if (seedNo < 1 || seedNo > approvedTeams.size()) {
                        throw new AppException(ErrorCode.BAD_REQUEST,
                                "Thứ tự hạt giống phải từ 1 đến " + approvedTeams.size());
                    }
                    if (!usedSeedNumbers.add(seedNo)) {
                        throw new AppException(ErrorCode.BAD_REQUEST,
                                "Thứ tự hạt giống #" + seedNo + " bị trùng lặp");
                    }
                    result.put(teamId, seedNo);
                }
            }
        } else {
            for (Team t : approvedTeams) {
                if (t.getSeedNumber() != null) {
                    result.put(t.getId(), t.getSeedNumber());
                }
            }
        }
        return result;
    }

    private void clearPreviousDrawForEvent(Long tournamentId, Long eventId, List<Team> teams) {
        for (Team t : teams) {
            if (t.getGroupId() != null) {
                t.setGroupId(null);
            }
        }
        teamRepository.saveAll(teams);
        teamRepository.flush();

        if (eventId != null) {
            matchRepository.clearNextMatchLinksByTournamentIdAndEventId(tournamentId, eventId);
            matchRepository.deleteByTournamentIdAndEventId(tournamentId, eventId);
            matchRepository.flush();
            groupRepository.deleteByTournamentIdAndEventId(tournamentId, eventId);
            groupRepository.flush();
            stageRepository.deleteByTournamentIdAndEventId(tournamentId, eventId);
            stageRepository.flush();
        } else {
            matchRepository.clearNextMatchLinksByTournamentIdAndEventIdIsNull(tournamentId);
            matchRepository.deleteByTournamentIdAndEventIdIsNull(tournamentId);
            matchRepository.flush();
            groupRepository.deleteByTournamentIdAndEventIdIsNull(tournamentId);
            groupRepository.flush();
            stageRepository.deleteByTournamentIdAndEventIdIsNull(tournamentId);
            stageRepository.flush();
        }
    }

    private List<GeneratedMatch> generateMatchesByFormat(
            String format, DrawResult drawResult, int qualifiersPerGroup, String eventPrefix) {
        if ("ROUND_ROBIN".equals(format)) {
            if (drawResult.groups().size() == 1) {
                return matchGenerator.generateRoundRobin(drawResult.groups().getFirst().teams(), null, "RR-");
            }
            List<GeneratedMatch> all = new ArrayList<>();
            for (int g = 0; g < drawResult.groups().size(); g++) {
                DrawGroupResult grp = drawResult.groups().get(g);
                all.addAll(matchGenerator.generateRoundRobin(grp.teams(), grp.groupName(), "G" + (char) ('A' + g) + "-"));
            }
            return all;
        }
        if ("KNOCKOUT".equals(format)) {
            List<DrawTeamInput> ordered = drawResult.groups().stream()
                    .flatMap(g -> g.teams().stream())
                    .toList();
            return matchGenerator.generateKnockout(ordered, "KO-");
        }
        return matchGenerator.generateGroupAndKnockout(drawResult.groups(), qualifiersPerGroup);
    }

    private String buildMatchCodePrefix(TournamentEvent event) {
        if (event == null || event.getEventCode() == null || event.getEventCode().isBlank()) {
            return "";
        }
        String clean = event.getEventCode().replaceAll("[^A-Za-z0-9]", "").toUpperCase();
        if (clean.length() > 10) {
            clean = clean.substring(0, 10);
        }
        return clean + "-";
    }

    private String applyEventPrefix(String rawCode, String eventPrefix) {
        if (eventPrefix == null || eventPrefix.isEmpty()) {
            return rawCode;
        }
        String combined = eventPrefix + rawCode;
        return combined.length() > 30 ? combined.substring(0, 30) : combined;
    }

    private StageDto toStageDto(Stage s) {
        return new StageDto(s.getId(), s.getTournamentId(), s.getEventId(), s.getName(), s.getStageType(), s.getStageOrder());
    }

    private MatchDto toMatchDto(
            Match m,
            Map<Long, String> stageTypeById,
            Map<Long, String> groupNameById,
            Map<Long, String> teamNameById) {
        return new MatchDto(
                m.getId(),
                m.getTournamentId(),
                m.getEventId(),
                m.getStageId(),
                stageTypeById.get(m.getStageId()),
                m.getGroupId(),
                m.getGroupId() != null ? groupNameById.get(m.getGroupId()) : null,
                m.getMatchCode(),
                m.getRoundNumber(),
                m.getMatchOrder(),
                m.getTeamAId(),
                m.getTeamAId() != null ? teamNameById.get(m.getTeamAId()) : null,
                m.getTeamBId(),
                m.getTeamBId() != null ? teamNameById.get(m.getTeamBId()) : null,
                m.getVenueId(),
                m.getScheduledDate(),
                m.getScheduledStartTime(),
                m.getScheduledEndTime(),
                m.getStatus(),
                m.getNextMatchId(),
                m.getNextMatchSlot(),
                m.isBye()
        );
    }
}
