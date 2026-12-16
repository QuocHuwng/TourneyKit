package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.UserRepository;
import com.tourneykit.modules.draw.entity.DrawHistory;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.draw.repository.DrawHistoryRepository;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.match.repository.MatchResultRepository;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stage B1 Verification: V6 Operations Event-Scope + 5 Operations Entities/Repositories
 * validated strictly with hibernate.ddl-auto=validate.
 */
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ActiveProfiles("test")
class OperationsEventScopeIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private TournamentRepository tournamentRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private StageRepository stageRepository;
    @Autowired private TournamentGroupRepository groupRepository;
    @Autowired private DrawHistoryRepository drawHistoryRepository;
    @Autowired private MatchRepository matchRepository;
    @Autowired private MatchResultRepository matchResultRepository;
    @Autowired private ObjectMapper objectMapper;

    @Test
    @Transactional
    void operationsEntitiesAndRepositories_persistEventScopedAndLegacyNullCleanly() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        User org = userRepository.save(User.builder()
                .email("b1-org-" + sfx + "@test.vn")
                .passwordHash("hash")
                .fullName("B1 Org")
                .emailVerified(true)
                .build());

        Tournament tA = tournamentRepository.save(Tournament.builder()
                .code("b1-ta-" + sfx)
                .inviteCode("TK-A" + sfx.toUpperCase())
                .title("Giải B1 A")
                .sport("Cầu lông")
                .createdBy(org.getId())
                .build());

        Tournament tB = tournamentRepository.save(Tournament.builder()
                .code("b1-tb-" + sfx)
                .inviteCode("TK-B" + sfx.toUpperCase())
                .title("Giải B1 B")
                .sport("Cầu lông")
                .createdBy(org.getId())
                .build());

        TournamentEvent evA = eventRepository.save(TournamentEvent.builder()
                .tournamentId(tA.getId())
                .eventCode("MS")
                .name("Đơn nam")
                .participationType(ParticipationType.INDIVIDUAL)
                .build());

        TournamentEvent evB = eventRepository.save(TournamentEvent.builder()
                .tournamentId(tB.getId())
                .eventCode("MS")
                .name("Đơn nam B")
                .participationType(ParticipationType.INDIVIDUAL)
                .build());

        // 1. Event-scoped Stage, Group, DrawHistory, Match, MatchResult
        Stage stage = stageRepository.saveAndFlush(Stage.builder()
                .tournamentId(tA.getId())
                .eventId(evA.getId())
                .name("Vòng bảng")
                .stageType("GROUP")
                .stageOrder(1)
                .build());

        TournamentGroup group = groupRepository.saveAndFlush(TournamentGroup.builder()
                .tournamentId(tA.getId())
                .eventId(evA.getId())
                .stageId(stage.getId())
                .name("Bảng A")
                .displayOrder(1)
                .build());

        Team teamA = teamRepository.saveAndFlush(Team.builder()
                .tournamentId(tA.getId())
                .eventId(evA.getId())
                .entryType(ParticipationType.INDIVIDUAL)
                .name("VĐV A")
                .captainName("VĐV A")
                .captainEmail("a@b1.vn")
                .registrationStatus("APPROVED")
                .groupId(group.getId())
                .build());

        Team teamB = teamRepository.saveAndFlush(Team.builder()
                .tournamentId(tA.getId())
                .eventId(evA.getId())
                .entryType(ParticipationType.INDIVIDUAL)
                .name("VĐV B")
                .captainName("VĐV B")
                .captainEmail("b@b1.vn")
                .registrationStatus("APPROVED")
                .groupId(group.getId())
                .build());

        DrawHistory history = drawHistoryRepository.saveAndFlush(DrawHistory.builder()
                .tournamentId(tA.getId())
                .eventId(evA.getId())
                .drawType("INITIAL_DRAW")
                .randomSeed("seed-b1-2026")
                .inputSnapshotJson("{\"teams\":2}")
                .resultSnapshotJson("{\"groups\":1}")
                .drawnBy(org.getId())
                .build());

        Match match = matchRepository.saveAndFlush(Match.builder()
                .tournamentId(tA.getId())
                .eventId(evA.getId())
                .stageId(stage.getId())
                .groupId(group.getId())
                .matchCode("M1-" + sfx)
                .roundNumber(1)
                .matchOrder(1)
                .teamAId(teamA.getId())
                .teamBId(teamB.getId())
                .scheduledDate(LocalDate.of(2026, 8, 22))
                .scheduledStartTime(LocalTime.of(8, 0))
                .scheduledEndTime(LocalTime.of(8, 30))
                .status("COMPLETED")
                .build());

        MatchResult result = matchResultRepository.saveAndFlush(MatchResult.builder()
                .matchId(match.getId())
                .scoreA(2)
                .scoreB(1)
                .winnerTeamId(teamA.getId())
                .outcomeType("NORMAL")
                .recordedBy(org.getId())
                .build());

        assertThat(stageRepository.findByTournamentIdAndEventIdOrderByStageOrderAscIdAsc(tA.getId(), evA.getId()))
                .hasSize(1);
        assertThat(groupRepository.findByTournamentIdAndEventIdOrderByDisplayOrderAscIdAsc(tA.getId(), evA.getId()))
                .hasSize(1);
        assertThat(drawHistoryRepository.findByTournamentIdAndEventIdOrderByDrawnAtDescIdDesc(tA.getId(), evA.getId()))
                .hasSize(1);
        assertThat(matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tA.getId(), evA.getId()))
                .hasSize(1);
        assertThat(matchResultRepository.findByMatchId(match.getId())).isPresent();
        assertThat(objectMapper.writeValueAsString(match)).contains("matchCode");
        assertThat(objectMapper.writeValueAsString(result)).contains("winnerTeamId");
        assertThat(objectMapper.writeValueAsString(history)).contains("seed-b1-2026");

        // 2. Legacy compatibility: nullable event_id = NULL still allowed
        Stage legacyStage = stageRepository.saveAndFlush(Stage.builder()
                .tournamentId(tA.getId())
                .eventId(null)
                .name("Legacy Stage")
                .stageType("KNOCKOUT")
                .stageOrder(2)
                .build());
        assertThat(legacyStage.getEventId()).isNull();

        // 3. Composite FK guard: stage in tA CANNOT reference event in tB
        assertThatThrownBy(() -> stageRepository.saveAndFlush(Stage.builder()
                .tournamentId(tA.getId())
                .eventId(evB.getId())
                .name("Cross Tourney Stage")
                .stageType("GROUP")
                .stageOrder(3)
                .build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
