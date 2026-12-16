package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportRepository;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import java.util.ArrayList;
import java.util.List;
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
class MatchResultsAndStandingsApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private TournamentGroupRepository groupRepository;
    @Autowired private StageRepository stageRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private MatchRepository matchRepository;
    @Autowired private MatchResultRepository matchResultRepository;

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

    private void seedApprovedTeams(Long tournamentId, Long eventId, int count, String prefix) {
        for (int i = 1; i <= count; i++) {
            teamRepository.save(Team.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .entryType(ParticipationType.TEAM)
                    .name(prefix + " " + i)
                    .captainName("Cap " + i)
                    .captainEmail("cap" + i + "@b4.vn")
                    .registrationStatus("APPROVED")
                    .build());
        }
    }

    private void runDraw(String token, Long tid, Long eventId, String format, int groupCount) throws Exception {
        mockMvc.perform(post("/api/tournaments/" + tid + "/draw")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId":%d,
                                  "drawFormat":"%s",
                                  "groupCount":%d,
                                  "qualifiersPerGroup":2,
                                  "randomSeed":"B4-SEED-%d"
                                }
                                """.formatted(eventId, format, groupCount, eventId)))
                .andExpect(status().isOk());
    }

    @Test
    void fullKnockoutLifecycle_advancement_bye_rbac_crossTournament_concurrencyAndRollback() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String orgToken = registerUser("org-b4-ko-" + suffix + "@tourneykit.vn", "BTC B4 KO");
        String outsiderToken = registerUser("out-b4-ko-" + suffix + "@tourneykit.vn", "Outsider");
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        Long tid = createTournament(orgToken, "KO Cup " + suffix, football.getId(), "KNOCKOUT");
        Long otherTid = createTournament(orgToken, "Other Cup " + suffix, football.getId(), "KNOCKOUT");
        TournamentEvent ev = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid).get(0);

        // 5 teams -> generates 8-slot bracket with BYEs in round 1
        seedApprovedTeams(tid, ev.getId(), 5, "KOFC");
        runDraw(orgToken, tid, ev.getId(), "KNOCKOUT", 1);

        List<Match> matches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, ev.getId());
        Match byeMatch = matches.stream().filter(Match::isBye).findFirst().orElseThrow();
        Match r1Playable = matches.stream()
                .filter(m -> !m.isBye() && m.getRoundNumber() == 1 && m.getTeamAId() != null && m.getTeamBId() != null)
                .findFirst().orElseThrow();
        Match tbdFinal = matches.stream()
                .filter(m -> m.getTeamAId() == null || m.getTeamBId() == null)
                .filter(m -> !m.isBye())
                .findFirst().orElseThrow();

        // 1) Reject BYE match and TBD match (400)
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + byeMatch.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":2,\"scoreB\":0}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + tbdFinal.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":2,\"scoreB\":0}"))
                .andExpect(status().isBadRequest());

        // 2) Reject invalid score (negative -> 400) and Knockout draw without penalty (-> 400)
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":-1,\"scoreB\":2}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":1,\"scoreB\":1}"))
                .andExpect(status().isBadRequest());

        // 3) RBAC: non-organizer blocked (403) & cross-tournament matchId rejected (404)
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":2,\"scoreB\":1}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/tournaments/" + otherTid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":2,\"scoreB\":1}"))
                .andExpect(status().isNotFound());

        // 4) Submit valid draft result (201), then update draft (200)
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":1,\"scoreB\":0,\"note\":\"Nháp 1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.resultStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.winnerTeamId").value(r1Playable.getTeamAId()));

        mockMvc.perform(put("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":3,\"scoreB\":1,\"note\":\"Cập nhật nháp\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scoreA").value(3))
                .andExpect(jsonPath("$.data.resultStatus").value("DRAFT"));

        // 5) Two concurrent confirm requests -> exactly [200, 409]
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result/confirm")
                                .header("Authorization", "Bearer " + orgToken))
                        .andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();
        List<Integer> statuses = List.of(futures.get(0).get(), futures.get(1).get());
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);

        // 6) Confirmed result cannot be confirmed again (409) or edited (409)
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result/confirm")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/tournaments/" + tid + "/matches/" + r1Playable.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":0,\"scoreB\":5}"))
                .andExpect(status().isConflict());

        // 7) Verify winner advanced into exact slot of nextMatch and loser was NOT advanced
        Match nextMatch = matchRepository.findById(r1Playable.getNextMatchId()).orElseThrow();
        Long expectedWinner = r1Playable.getTeamAId();
        Long loser = r1Playable.getTeamBId();
        if ("TEAM_A".equalsIgnoreCase(r1Playable.getNextMatchSlot()) || "A".equalsIgnoreCase(r1Playable.getNextMatchSlot())) {
            assertThat(nextMatch.getTeamAId()).isEqualTo(expectedWinner);
            assertThat(nextMatch.getTeamBId()).isNotEqualTo(loser);
        } else {
            assertThat(nextMatch.getTeamBId()).isEqualTo(expectedWinner);
            assertThat(nextMatch.getTeamAId()).isNotEqualTo(loser);
        }

        // 8) Rollback test: if nextMatch is already COMPLETED, confirming source match MUST fail (409) and roll back!
        Long tidRb = createTournament(orgToken, "KO Rollback " + suffix, football.getId(), "KNOCKOUT");
        TournamentEvent evRb = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tidRb).get(0);
        seedApprovedTeams(tidRb, evRb.getId(), 4, "RBFC");
        runDraw(orgToken, tidRb, evRb.getId(), "KNOCKOUT", 1);

        List<Match> rbMatches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tidRb, evRb.getId());
        Match semi = rbMatches.stream().filter(m -> m.getRoundNumber() == 1).findFirst().orElseThrow();
        Match fin = matchRepository.findById(semi.getNextMatchId()).orElseThrow();
        fin.setStatus("COMPLETED");
        matchRepository.saveAndFlush(fin);

        mockMvc.perform(post("/api/tournaments/" + tidRb + "/matches/" + semi.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":2,\"scoreB\":0}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/tournaments/" + tidRb + "/matches/" + semi.getId() + "/result/confirm")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isConflict());

        // Verify full rollback: semi is STILL not COMPLETED and result is STILL DRAFT
        Match semiAfter = matchRepository.findById(semi.getId()).orElseThrow();
        MatchResult semiResAfter = matchResultRepository.findByMatchId(semi.getId()).orElseThrow();
        assertThat(semiAfter.getStatus()).isNotEqualTo("COMPLETED");
        assertThat(semiResAfter.getResultStatus()).isEqualTo("DRAFT");
    }

    @Test
    void standingsConfirmedOnly_eventAndGroupIsolation_rankingRules() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String orgToken = registerUser("org-b4-st-" + suffix + "@tourneykit.vn", "BTC B4 Standings");
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        Long tid = createTournament(orgToken, "Group Cup " + suffix, football.getId(), "GROUP_KNOCKOUT");
        TournamentEvent evA = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid).get(0);
        TournamentEvent evB = eventRepository.save(TournamentEvent.builder()
                .tournamentId(tid)
                .eventCode("EV_B_" + suffix)
                .name("Nội dung B")
                .participationType(ParticipationType.TEAM)
                .minParticipants(1)
                .maxParticipants(11)
                .displayOrder(2)
                .active(true)
                .build());

        seedApprovedTeams(tid, evA.getId(), 8, "GrpA");
        seedApprovedTeams(tid, evB.getId(), 4, "GrpB");
        runDraw(orgToken, tid, evA.getId(), "GROUP_KNOCKOUT", 2);
        runDraw(orgToken, tid, evB.getId(), "ROUND_ROBIN", 1);

        List<TournamentGroup> evAGroups = groupRepository.findByTournamentIdAndEventIdOrderByDisplayOrderAscIdAsc(tid, evA.getId());
        assertThat(evAGroups).hasSize(2);
        TournamentGroup group1 = evAGroups.get(0);

        List<Stage> evAStages = stageRepository.findByTournamentIdAndEventIdOrderByStageOrderAscIdAsc(tid, evA.getId());
        Long groupStageId = evAStages.stream()
                .filter(s -> "GROUP".equalsIgnoreCase(s.getStageType()))
                .findFirst().orElseThrow().getId();

        List<Match> group1Matches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, evA.getId())
                .stream()
                .filter(m -> groupStageId.equals(m.getStageId()) && group1.getId().equals(m.getGroupId()))
                .toList();

        Match m1 = group1Matches.get(0);

        // Submit DRAFT result -> standings MUST still show 0 played!
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + m1.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":4,\"scoreB\":1}"))
                .andExpect(status().isCreated());

        MvcResult beforeConfirm = mockMvc.perform(get("/api/tournaments/" + tid + "/standings")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(evA.getId()))
                        .param("groupId", String.valueOf(group1.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groups.length()").value(1))
                .andReturn();
        JsonNode rowsBefore = objectMapper.readTree(beforeConfirm.getResponse().getContentAsString())
                .path("data").path("groups").get(0).path("rows");
        for (JsonNode row : rowsBefore) {
            assertThat(row.path("played").asInt()).isEqualTo(0);
        }

        // Confirm result -> standings immediately updates: winner #1 with 3 pts, GD +3!
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + m1.getId() + "/result/confirm")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/tournaments/" + tid + "/standings")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(evA.getId()))
                        .param("groupId", String.valueOf(group1.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.groups[0].rows[0].teamId").value(m1.getTeamAId()))
                .andExpect(jsonPath("$.data.groups[0].rows[0].points").value(3))
                .andExpect(jsonPath("$.data.groups[0].rows[0].goalDiff").value(3))
                .andExpect(jsonPath("$.data.groups[0].rows[0].played").value(1));

        // Event isolation: Event B standings unaffected (0 played)
        MvcResult evBRes = mockMvc.perform(get("/api/tournaments/" + tid + "/standings")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(evB.getId())))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode evBRows = objectMapper.readTree(evBRes.getResponse().getContentAsString())
                .path("data").path("groups").get(0).path("rows");
        for (JsonNode row : evBRows) {
            assertThat(row.path("played").asInt()).isEqualTo(0);
        }
    }
}
