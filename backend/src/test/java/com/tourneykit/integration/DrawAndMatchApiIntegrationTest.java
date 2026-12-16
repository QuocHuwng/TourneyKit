package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.draw.dto.DrawDtos.ExecuteDrawRequest;
import com.tourneykit.modules.draw.repository.DrawHistoryRepository;
import com.tourneykit.modules.draw.repository.StageRepository;
import com.tourneykit.modules.draw.repository.TournamentGroupRepository;
import com.tourneykit.modules.draw.service.DrawAndMatchService;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportRepository;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DrawAndMatchApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private StageRepository stageRepository;
    @Autowired private TournamentGroupRepository groupRepository;
    @Autowired private MatchRepository matchRepository;
    @Autowired private DrawHistoryRepository drawHistoryRepository;
    @Autowired private DrawAndMatchService drawAndMatchService;

    private String registerUser(String email, String fullName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password@123","fullName":"%s"}
                                """.formatted(email, fullName)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    private Long createTournament(String token, String title, Long sportId, String format) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","sportId":%d,"visibility":"PUBLIC","format":"%s"}
                                """.formatted(title, sportId, format)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    private List<Team> seedApprovedTeams(Long tournamentId, Long eventId, int count, String prefix) {
        List<Team> list = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            list.add(teamRepository.save(Team.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .entryType(ParticipationType.TEAM)
                    .name(prefix + " " + i)
                    .captainName("Cap " + i)
                    .captainEmail("cap" + i + "@draw.vn")
                    .registrationStatus("APPROVED")
                    .build()));
        }
        return list;
    }

    @Test
    void groupKnockout_reproducibility_approvedFilter_redrawAndCompletedLock() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String orgToken = registerUser("draw-org-" + sfx + "@test.vn", "BTC Draw");
        String outsiderToken = registerUser("draw-out-" + sfx + "@test.vn", "Outsider");

        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();
        Long tournamentId = createTournament(orgToken, "Draw GK " + sfx, football.getId(), "GROUP_KNOCKOUT");
        Long eventId = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId).getFirst().getId();

        List<Team> approved = seedApprovedTeams(tournamentId, eventId, 8, "FC");
        // Add 1 PENDING and 1 REJECTED team -> MUST NOT appear in draw!
        teamRepository.save(Team.builder()
                .tournamentId(tournamentId).eventId(eventId).entryType(ParticipationType.TEAM)
                .name("FC Pending").captainName("P").captainEmail("p@draw.vn").registrationStatus("PENDING").build());
        teamRepository.save(Team.builder()
                .tournamentId(tournamentId).eventId(eventId).entryType(ParticipationType.TEAM)
                .name("FC Rejected").captainName("R").captainEmail("r@draw.vn").registrationStatus("REJECTED").build());

        // Outsider blocked (403)
        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/draw")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"GROUP_KNOCKOUT","groupCount":2}
                                """.formatted(eventId)))
                .andExpect(status().isForbidden());

        // 1. Execute GROUP_KNOCKOUT draw (8 teams, 2 groups, 2 qualifiers/group, 4 seeds, fixed randomSeed)
        String fixedSeed = "SEED-GK-" + sfx;
        String drawBody = """
                {
                  "eventId": %d,
                  "drawFormat": "GROUP_KNOCKOUT",
                  "groupCount": 2,
                  "qualifiersPerGroup": 2,
                  "randomSeed": "%s",
                  "teamSeeds": {"%d": 1, "%d": 2, "%d": 3, "%d": 4},
                  "note": "Initial GK Draw"
                }
                """.formatted(eventId, fixedSeed,
                approved.get(0).getId(), approved.get(1).getId(), approved.get(2).getId(), approved.get(3).getId());

        JsonNode run1 = objectMapper.readTree(mockMvc.perform(post("/api/tournaments/" + tournamentId + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(drawBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reDraw").value(false))
                .andExpect(jsonPath("$.data.randomSeed").value(fixedSeed))
                .andExpect(jsonPath("$.data.groups.length()").value(2))
                .andExpect(jsonPath("$.data.stages.length()").value(2))
                .andExpect(jsonPath("$.data.matches.length()").value(15))
                .andReturn().getResponse().getContentAsString()).path("data");

        // Verify knockout semifinal -> final nextMatchId linkage
        List<Match> koMatches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId, eventId)
                .stream()
                .filter(m -> m.getGroupId() == null)
                .toList();
        assertThat(koMatches).hasSize(3);
        long linkedToFinal = koMatches.stream().filter(m -> m.getNextMatchId() != null).count();
        assertThat(linkedToFinal).isEqualTo(2);

        // 2. Re-draw with EXACT same randomSeed -> 100% identical group & revealSteps, history preserved (2 entries)
        JsonNode run2 = objectMapper.readTree(mockMvc.perform(post("/api/tournaments/" + tournamentId + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(drawBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reDraw").value(true))
                .andExpect(jsonPath("$.data.matches.length()").value(15))
                .andReturn().getResponse().getContentAsString()).path("data");

        assertThat(run2.path("revealSteps")).isEqualTo(run1.path("revealSteps"));
        assertThat(drawHistoryRepository.findByTournamentIdAndEventIdOrderByDrawnAtDescIdDesc(tournamentId, eventId))
                .hasSize(2);
        // No orphan matches or groups after re-draw
        assertThat(matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId, eventId))
                .hasSize(15);
        assertThat(groupRepository.findByTournamentIdAndEventIdOrderByDisplayOrderAscIdAsc(tournamentId, eventId))
                .hasSize(2);

        // 3. Once any match is COMPLETED, re-draw MUST be blocked with 409 CONFLICT
        Match firstMatch = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId, eventId)
                .getFirst();
        firstMatch.setStatus("COMPLETED");
        matchRepository.save(firstMatch);

        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(drawBody))
                .andExpect(status().isConflict());
    }

    @Test
    void roundRobinAndKnockoutWithOddTeamsAndByes_plusMultiEventIsolationAndCrossTournamentGuard() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String orgToken = registerUser("multi-draw-" + sfx + "@test.vn", "BTC Multi Draw");

        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();
        Long t1 = createTournament(orgToken, "BD Multi Draw " + sfx, badminton.getId(), "KNOCKOUT");
        Long t2 = createTournament(orgToken, "BD Other " + sfx, badminton.getId(), "KNOCKOUT");

        List<TournamentEvent> t1Events = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t1);
        Long msEventId = t1Events.stream().filter(e -> "MS".equals(e.getEventCode())).findFirst().orElseThrow().getId();
        Long mdEventId = t1Events.stream().filter(e -> "MD".equals(e.getEventCode())).findFirst().orElseThrow().getId();
        Long t2EventId = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(t2).getFirst().getId();

        // Seed 5 approved players in MS (odd -> ROUND_ROBIN produces 5*4/2 = 10 matches)
        seedApprovedTeams(t1, msEventId, 5, "MS-Player");
        // Seed 6 approved pairs in MD (non-power-of-2 -> KNOCKOUT produces 7 matches with 2 BYEs)
        seedApprovedTeams(t1, mdEventId, 6, "MD-Pair");
        // Seed 1 team in t2 to test cross-tournament teamSeeds guard
        Team foreignTeam = seedApprovedTeams(t2, t2EventId, 1, "Foreign").getFirst();

        // Cross-tournament eventId -> 404
        mockMvc.perform(post("/api/tournaments/" + t1 + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"KNOCKOUT"}
                                """.formatted(t2EventId)))
                .andExpect(status().isNotFound());

        // Cross-tournament teamId in teamSeeds -> 400
        mockMvc.perform(post("/api/tournaments/" + t1 + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"ROUND_ROBIN","teamSeeds":{"%d":1}}
                                """.formatted(msEventId, foreignTeam.getId())))
                .andExpect(status().isBadRequest());

        // Draw MS (ROUND_ROBIN, 5 teams -> 10 matches)
        mockMvc.perform(post("/api/tournaments/" + t1 + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"ROUND_ROBIN","randomSeed":"MS-SEED-%s"}
                                """.formatted(msEventId, sfx)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches.length()").value(10));

        // Draw MD (KNOCKOUT, 6 teams -> 7 bracket matches with 2 BYE matches)
        JsonNode mdRes = objectMapper.readTree(mockMvc.perform(post("/api/tournaments/" + t1 + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"KNOCKOUT","randomSeed":"MD-SEED-%s"}
                                """.formatted(mdEventId, sfx)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches.length()").value(7))
                .andReturn().getResponse().getContentAsString()).path("data");

        long byeCount = 0;
        for (JsonNode m : mdRes.path("matches")) {
            if (m.path("bye").asBoolean()) byeCount++;
        }
        assertThat(byeCount).isEqualTo(2);

        // Event isolation: MS matches still 10, MD matches still 7, history endpoints filter properly
        mockMvc.perform(get("/api/tournaments/" + t1 + "/matches")
                        .param("eventId", String.valueOf(msEventId))
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(10));

        mockMvc.perform(get("/api/tournaments/" + t1 + "/draw/history")
                        .param("eventId", String.valueOf(mdEventId))
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void concurrentDrawRequests_serializeCleanlyWithoutOrphanData() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String orgEmail = "conc-draw-" + sfx + "@test.vn";
        String orgToken = registerUser(orgEmail, "BTC Conc Draw");

        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();
        Long tournamentId = createTournament(orgToken, "Conc Draw " + sfx, football.getId(), "KNOCKOUT");
        Long eventId = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId).getFirst().getId();
        seedApprovedTeams(tournamentId, eventId, 4, "Team");

        ExecuteDrawRequest req1 = new ExecuteDrawRequest(eventId, "KNOCKOUT", 1, null, "CONC-1-" + sfx, null, "Thread 1");
        ExecuteDrawRequest req2 = new ExecuteDrawRequest(eventId, "KNOCKOUT", 1, null, "CONC-2-" + sfx, null, "Thread 2");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<?> f1 = pool.submit(() -> {
            ready.countDown();
            try {
                start.await();
                drawAndMatchService.executeDraw(tournamentId, req1, orgEmail);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Future<?> f2 = pool.submit(() -> {
            ready.countDown();
            try {
                start.await();
                drawAndMatchService.executeDraw(tournamentId, req2, orgEmail);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        ready.await();
        start.countDown();
        f1.get();
        f2.get();
        pool.shutdown();

        // Both serialized cleanly: exactly 3 matches (4-team knockout), 1 stage, 2 history records, 0 orphans!
        assertThat(matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId, eventId))
                .hasSize(3);
        assertThat(stageRepository.findByTournamentIdAndEventIdOrderByStageOrderAscIdAsc(tournamentId, eventId))
                .hasSize(1);
        assertThat(drawHistoryRepository.findByTournamentIdAndEventIdOrderByDrawnAtDescIdDesc(tournamentId, eventId))
                .hasSize(2);
    }
}
