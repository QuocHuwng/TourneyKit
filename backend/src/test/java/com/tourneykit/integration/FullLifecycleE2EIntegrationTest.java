package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.draw.repository.DrawHistoryRepository;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportRepository;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Stage B5 — Full Lifecycle E2E Integration Test (H2):
 * Covers Steps 1-8 across ROUND_ROBIN, KNOCKOUT, GROUP_KNOCKOUT,
 * Dynamic Registration, Schedule, Match Results, Knockout Advancement,
 * Standings, Public Spectator View, Tournament Completion, Security & DB Integrity Audit.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FullLifecycleE2EIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentRepository tournamentRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private MatchRepository matchRepository;
    @Autowired private DrawHistoryRepository drawHistoryRepository;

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

    @Test
    void fullMultiEventLifecycle_publicView_completionAndDbIntegrityAudit() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String orgToken = registerUser("b5-org-" + suffix + "@tourneykit.vn", "BTC Full Lifecycle");
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        // STEP 1: Tournament Setup (2 venues, 2 days, ranking rules 3-1-0)
        MvcResult createRes = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "B5 Full Lifecycle Cup %s",
                                  "sportId": %d,
                                  "visibility": "PUBLIC",
                                  "format": "GROUP_KNOCKOUT",
                                  "startDate": "2026-11-10",
                                  "endDate": "2026-11-12",
                                  "matchDurationMinutes": 45,
                                  "minRestMinutes": 30,
                                  "maxMatchesPerDay": 3,
                                  "pointsWin": 3,
                                  "pointsDraw": 1,
                                  "pointsLoss": 0,
                                  "venueNames": ["Sân Trung Tâm", "Sân Phụ 1"]
                                }
                                """.formatted(suffix, football.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode tourNode = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data");
        Long tid = tourNode.path("id").asLong();
        String code = tourNode.path("code").asText();

        TournamentEvent evGroup = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid).get(0);
        TournamentEvent evKo = eventRepository.save(TournamentEvent.builder()
                .tournamentId(tid)
                .eventCode("KO_OPEN_" + suffix)
                .name("Cúp Loại Trực Tiếp")
                .participationType(ParticipationType.TEAM)
                .minParticipants(1)
                .maxParticipants(11)
                .displayOrder(2)
                .active(true)
                .build());

        // STEP 2: Team Registration (Event A: 4 APPROVED + 1 PENDING + 1 REJECTED; Event B: 4 APPROVED)
        for (int i = 1; i <= 4; i++) {
            teamRepository.save(Team.builder()
                    .tournamentId(tid).eventId(evGroup.getId()).entryType(ParticipationType.TEAM)
                    .name("RR Team " + i).captainName("Cap " + i).captainEmail("rr" + i + "@b5.vn")
                    .registrationStatus("APPROVED").build());
            teamRepository.save(Team.builder()
                    .tournamentId(tid).eventId(evKo.getId()).entryType(ParticipationType.TEAM)
                    .name("KO Team " + i).captainName("CapKO " + i).captainEmail("ko" + i + "@b5.vn")
                    .registrationStatus("APPROVED").build());
        }
        teamRepository.save(Team.builder()
                .tournamentId(tid).eventId(evGroup.getId()).entryType(ParticipationType.TEAM)
                .name("Pending FC").captainName("P").captainEmail("p@b5.vn")
                .registrationStatus("PENDING").build());
        teamRepository.save(Team.builder()
                .tournamentId(tid).eventId(evGroup.getId()).entryType(ParticipationType.TEAM)
                .name("Rejected FC").captainName("R").captainEmail("r@b5.vn")
                .registrationStatus("REJECTED").build());

        // Verify draw candidates ONLY returns 4 APPROVED for evGroup
        mockMvc.perform(get("/api/tournaments/" + tid + "/draw/candidates")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(evGroup.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));

        // STEP 3: Draw & Match Generation (ROUND_ROBIN for evGroup + KNOCKOUT for evKo)
        mockMvc.perform(post("/api/tournaments/" + tid + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"ROUND_ROBIN","randomSeed":"B5-RR-%s"}
                                """.formatted(evGroup.getId(), suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches.length()").value(6));

        mockMvc.perform(post("/api/tournaments/" + tid + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventId":%d,"drawFormat":"KNOCKOUT","randomSeed":"B5-KO-%s"}
                                """.formatted(evKo.getId(), suffix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matches.length()").value(3));

        assertThat(drawHistoryRepository.findByTournamentIdOrderByDrawnAtDescIdDesc(tid)).hasSize(2);

        // STEP 4: Schedule Management across BOTH events with cross-event venue protection
        mockMvc.perform(post("/api/tournaments/" + tid + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + evGroup.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(true))
                .andExpect(jsonPath("$.data.scheduledCount").value(6));

        mockMvc.perform(post("/api/tournaments/" + tid + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + evKo.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(true))
                .andExpect(jsonPath("$.data.scheduledCount").value(3));

        // STEP 5 & 6: Match Results + Knockout Advancement on evKo (Semis -> Final -> Champion)
        List<Match> koMatches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, evKo.getId());
        List<Match> semis = koMatches.stream().filter(m -> m.getRoundNumber() == 1).toList();
        Match koFinal = koMatches.stream().filter(m -> m.getRoundNumber() == 2).findFirst().orElseThrow();
        assertThat(semis).hasSize(2);

        // Submit DRAFT on Semi 1 -> Public endpoint MUST NOT leak unconfirmed draft score!
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + semis.get(0).getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":3,\"scoreB\":1}"))
                .andExpect(status().isCreated());

        MvcResult pubBefore = mockMvc.perform(get("/api/public/tournaments/" + code + "/matches")
                        .param("eventId", String.valueOf(evKo.getId())))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pubSemi1Before = objectMapper.readTree(pubBefore.getResponse().getContentAsString())
                .path("data").get(0);
        assertThat(pubSemi1Before.path("resultStatus").asText()).isEqualTo("PENDING");
        assertThat(pubSemi1Before.path("scoreA").isNull()).isTrue();

        // Confirm Semi 1 (Team A wins) & Semi 2 (Team B wins via penalty 1-1, pen 4-5)
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + semis.get(0).getId() + "/result/confirm")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.advancedToMatchId").value(koFinal.getId()));

        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + semis.get(1).getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":1,\"scoreB\":1,\"penaltyScoreA\":4,\"penaltyScoreB\":5}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + semis.get(1).getId() + "/result/confirm")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.advancedToMatchId").value(koFinal.getId()));

        // Reload Final -> both teams populated automatically!
        Match koFinalReady = matchRepository.findById(koFinal.getId()).orElseThrow();
        assertThat(koFinalReady.getTeamAId()).isEqualTo(semis.get(0).getTeamAId());
        assertThat(koFinalReady.getTeamBId()).isEqualTo(semis.get(1).getTeamBId());

        // Play & confirm Final -> Champion determined!
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + koFinal.getId() + "/result")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scoreA\":2,\"scoreB\":0}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + koFinal.getId() + "/result/confirm")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.winnerTeamId").value(koFinalReady.getTeamAId()));

        // STEP 8 Guard: evKo is 100% finished, BUT evGroup is NOT finished -> Tournament MUST NOT be COMPLETED!
        Tournament tMid = tournamentRepository.findById(tid).orElseThrow();
        assertThat(tMid.getStatus()).isNotEqualTo("COMPLETED");

        // STEP 7: Play & confirm all 6 Round-Robin matches of evGroup, then verify Standings & Public Standings
        List<Match> rrMatches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, evGroup.getId());
        for (int i = 0; i < rrMatches.size(); i++) {
            Match m = rrMatches.get(i);
            String scoreBody = (i % 3 == 0)
                    ? "{\"scoreA\":2,\"scoreB\":0}"
                    : (i % 3 == 1 ? "{\"scoreA\":1,\"scoreB\":1}" : "{\"scoreA\":0,\"scoreB\":3}");
            mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + m.getId() + "/result")
                            .header("Authorization", "Bearer " + orgToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(scoreBody))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/tournaments/" + tid + "/matches/" + m.getId() + "/result/confirm")
                            .header("Authorization", "Bearer " + orgToken))
                    .andExpect(status().isOk());
        }

        // Verify Organizer Standings and Public Standings match 100% (4 teams, each played 3)
        MvcResult orgStRes = mockMvc.perform(get("/api/tournaments/" + tid + "/standings")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(evGroup.getId())))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult pubStRes = mockMvc.perform(get("/api/public/tournaments/" + code + "/standings")
                        .param("eventId", String.valueOf(evGroup.getId())))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode orgRows = objectMapper.readTree(orgStRes.getResponse().getContentAsString())
                .path("data").path("groups").get(0).path("rows");
        JsonNode pubRows = objectMapper.readTree(pubStRes.getResponse().getContentAsString())
                .path("data").path("groups").get(0).path("rows");
        assertThat(orgRows.size()).isEqualTo(4);
        assertThat(pubRows).isEqualTo(orgRows);
        for (JsonNode r : orgRows) {
            assertThat(r.path("played").asInt()).isEqualTo(3);
        }

        // Verify Public Events, Teams (only 4 APPROVED, no Pending/Rejected), and Bracket
        mockMvc.perform(get("/api/public/tournaments/" + code + "/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
        mockMvc.perform(get("/api/public/tournaments/" + code + "/teams")
                        .param("eventId", String.valueOf(evGroup.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));
        mockMvc.perform(get("/api/public/tournaments/" + code + "/matches")
                        .param("eventId", String.valueOf(evKo.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[2].resultStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data[2].winnerTeamId").value(koFinalReady.getTeamAId()));

        // Now all events are done -> Organizer marks tournament COMPLETED
        mockMvc.perform(patch("/api/tournaments/" + tid + "/settings")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        // DATABASE INTEGRITY AUDIT (Direct SQL via JdbcTemplate)
        Integer orphanResults = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM results r LEFT JOIN matches m ON r.match_id = m.id WHERE m.id IS NULL",
                Integer.class);
        Integer invalidConfirmed = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM results r JOIN matches m ON r.match_id = m.id "
                        + "WHERE m.tournament_id = ? AND r.result_status = 'CONFIRMED' "
                        + "AND (r.confirmed_by IS NULL OR r.confirmed_at IS NULL OR m.status <> 'COMPLETED')",
                Integer.class, tid);
        Integer confirmedTotal = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM results r JOIN matches m ON r.match_id = m.id "
                        + "WHERE m.tournament_id = ? AND r.result_status = 'CONFIRMED'",
                Integer.class, tid);
        Integer auditCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tournament_id = ?",
                Integer.class, tid);

        assertThat(orphanResults).isZero();
        assertThat(invalidConfirmed).isZero();
        assertThat(confirmedTotal).isEqualTo(9); // 6 RR + 3 KO
        assertThat(auditCount).isGreaterThanOrEqualTo(20);
    }

    @Test
    void negativeAndSecurityAudit_allBoundaryAndRbacCases() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String orgToken = registerUser("b5-sec-org-" + suffix + "@tourneykit.vn", "BTC Sec");
        String outsiderToken = registerUser("b5-sec-out-" + suffix + "@tourneykit.vn", "Outsider Sec");
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        MvcResult t1Res = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Sec T1 %s","sportId":%d,"visibility":"PUBLIC","format":"KNOCKOUT"}
                                """.formatted(suffix, football.getId())))
                .andExpect(status().isCreated()).andReturn();
        Long tid1 = objectMapper.readTree(t1Res.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult t2Res = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Sec T2 %s","sportId":%d,"visibility":"PUBLIC","format":"KNOCKOUT"}
                                """.formatted(suffix, football.getId())))
                .andExpect(status().isCreated()).andReturn();
        Long tid2 = objectMapper.readTree(t2Res.getResponse().getContentAsString()).path("data").path("id").asLong();
        Long ev2Id = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid2).get(0).getId();

        // 1) Unauthenticated access blocked (403 in stateless Spring Security without entryPoint override)
        mockMvc.perform(get("/api/tournaments/" + tid1 + "/schedule"))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(get("/api/tournaments/" + tid1 + "/standings"))
                .andExpect(status().is4xxClientError());

        // 2) Outsider accessing Organizer APIs -> 403 FORBIDDEN
        mockMvc.perform(get("/api/tournaments/" + tid1 + "/schedule")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tournaments/" + tid1 + "/standings")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tournaments/" + tid1 + "/results")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // 3) Non-existent tournamentId -> 403/404 (access guard denies non-organizer on unknown id)
        mockMvc.perform(get("/api/tournaments/999999/standings")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().is4xxClientError());

        // 4) Cross-tournament eventId -> 404 NOT_FOUND
        mockMvc.perform(get("/api/tournaments/" + tid1 + "/standings")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(ev2Id)))
                .andExpect(status().isNotFound());

        // 5) Draw with insufficient APPROVED teams (0 teams) -> 400 BAD_REQUEST
        Long ev1Id = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid1).get(0).getId();
        mockMvc.perform(post("/api/tournaments/" + tid1 + "/draw")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + ev1Id + ",\"drawFormat\":\"KNOCKOUT\"}"))
                .andExpect(status().isBadRequest());
    }
}
