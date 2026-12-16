package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import java.time.LocalDate;
import java.time.LocalTime;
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
class ScheduleManagementApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentRepository tournamentRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private MatchRepository matchRepository;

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

    private Long createTournamentWithVenues(
            String token,
            String title,
            Long sportId,
            String format,
            int venueCount,
            LocalDate startDate,
            LocalDate endDate,
            int matchDurationMinutes,
            int minRestMinutes,
            int maxMatchesPerDay) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title":"%s",
                                  "sportId":%d,
                                  "visibility":"PUBLIC",
                                  "format":"%s",
                                  "startDate":"%s",
                                  "endDate":"%s",
                                  "matchDurationMinutes":%d,
                                  "minRestMinutes":%d,
                                  "maxMatchesPerDay":%d
                                }
                                """.formatted(
                                title, sportId, format, startDate, endDate,
                                matchDurationMinutes, minRestMinutes, maxMatchesPerDay)))
                .andExpect(status().isCreated())
                .andReturn();
        Long tid = objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        List<Venue> existing = venueRepository.findByTournamentIdOrderByIdAsc(tid);
        for (int i = existing.size() + 1; i <= venueCount; i++) {
            venueRepository.save(Venue.builder()
                    .tournamentId(tid)
                    .name("Sân " + i)
                    .locationNote("Khu " + i)
                    .active(true)
                    .build());
        }
        return tid;
    }

    private void seedApprovedTeams(Long tournamentId, Long eventId, int count, String prefix) {
        for (int i = 1; i <= count; i++) {
            teamRepository.save(Team.builder()
                    .tournamentId(tournamentId)
                    .eventId(eventId)
                    .entryType(ParticipationType.TEAM)
                    .name(prefix + " " + i)
                    .captainName("Cap " + i)
                    .captainEmail("cap" + i + "@sched.vn")
                    .registrationStatus("APPROVED")
                    .build());
        }
    }

    private void runDraw(String token, Long tournamentId, Long eventId, String format, int groupCount) throws Exception {
        mockMvc.perform(post("/api/tournaments/" + tournamentId + "/draw")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "eventId":%d,
                                  "drawFormat":"%s",
                                  "groupCount":%d,
                                  "qualifiersPerGroup":2,
                                  "randomSeed":"SCHED-SEED-%d"
                                }
                                """.formatted(eventId, format, groupCount, eventId)))
                .andExpect(status().isOk());
    }

    @Test
    void autoSchedule8TeamsAnd16TeamsAcrossVenues_andManualEditsWithConflicts() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String orgToken = registerUser("org-sched1-" + suffix + "@tourneykit.vn", "BTC Sched 1");
        String outsiderToken = registerUser("out-sched1-" + suffix + "@tourneykit.vn", "Outsider");
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        // 1) 8 teams, 2 venues, 2 days -> GROUP_KNOCKOUT
        LocalDate d1 = LocalDate.of(2026, 8, 1);
        LocalDate d2 = LocalDate.of(2026, 8, 2);
        Long tid8 = createTournamentWithVenues(
                orgToken, "Cup 8 Đội " + suffix, football.getId(), "GROUP_KNOCKOUT",
                2, d1, d2, 45, 45, 3);
        TournamentEvent ev8 = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid8).get(0);
        seedApprovedTeams(tid8, ev8.getId(), 8, "FC8");
        runDraw(orgToken, tid8, ev8.getId(), "GROUP_KNOCKOUT", 2);

        // Non-organizer is blocked with 403
        mockMvc.perform(post("/api/tournaments/" + tid8 + "/schedule/auto")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + ev8.getId() + "}"))
                .andExpect(status().isForbidden());

        // Auto schedule 8-team tournament -> all 15 matches (12 group + 3 knockout) scheduled
        MvcResult autoRes8 = mockMvc.perform(post("/api/tournaments/" + tid8 + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + ev8.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(true))
                .andExpect(jsonPath("$.data.unscheduledCount").value(0))
                .andReturn();
        JsonNode auto8Data = objectMapper.readTree(autoRes8.getResponse().getContentAsString()).path("data");
        assertThat(auto8Data.path("scheduledCount").asInt()).isEqualTo(15);

        // GET /schedule returns venues, dates, scheduledMatches, zero unscheduled
        mockMvc.perform(get("/api/tournaments/" + tid8 + "/schedule")
                        .header("Authorization", "Bearer " + orgToken)
                        .param("eventId", String.valueOf(ev8.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scheduledCount").value(15))
                .andExpect(jsonPath("$.data.unscheduledCount").value(0))
                .andExpect(jsonPath("$.data.venues.length()").value(2));

        // 2) Manual schedule edit tests on tid8
        List<Match> matches8 = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid8, ev8.getId());
        Match m1 = matches8.get(0);
        Match m2 = matches8.get(1);
        List<Venue> venues8 = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(tid8);

        // 2a) Venue conflict -> 409 CONFLICT
        mockMvc.perform(patch("/api/tournaments/" + tid8 + "/matches/" + m2.getId() + "/schedule")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "venueId": %d,
                                  "scheduledDate": "%s",
                                  "scheduledStartTime": "%s",
                                  "scheduledEndTime": "%s"
                                }
                                """.formatted(
                                m1.getVenueId(),
                                m1.getScheduledDate(),
                                m1.getScheduledStartTime(),
                                m1.getScheduledEndTime())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("VENUE_CONFLICT")));

        // 2b) Out of time window -> 409 CONFLICT
        mockMvc.perform(patch("/api/tournaments/" + tid8 + "/matches/" + m2.getId() + "/schedule")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "venueId": %d,
                                  "scheduledDate": "%s",
                                  "scheduledStartTime": "06:00",
                                  "scheduledEndTime": "06:45"
                                }
                                """.formatted(venues8.get(0).getId(), d1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("OUT_OF_TIME_WINDOW")));

        // 2c) Rest-time conflict -> find another match sharing a team with m1 and place 15 min after m1 (< 45 min rest)
        Match sharedTeamMatch = matches8.stream()
                .filter(m -> !m.getId().equals(m1.getId()) && m.getTeamAId() != null && m.getTeamBId() != null)
                .filter(m -> m.getTeamAId().equals(m1.getTeamAId()) || m.getTeamBId().equals(m1.getTeamAId()))
                .findFirst()
                .orElseThrow();
        LocalTime tooSoonStart = m1.getScheduledEndTime().plusMinutes(15);
        Long otherVenueId = venues8.stream()
                .map(Venue::getId)
                .filter(vid -> !vid.equals(m1.getVenueId()))
                .findFirst()
                .orElseThrow();
        mockMvc.perform(patch("/api/tournaments/" + tid8 + "/matches/" + sharedTeamMatch.getId() + "/schedule")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "venueId": %d,
                                  "scheduledDate": "%s",
                                  "scheduledStartTime": "%s",
                                  "scheduledEndTime": "%s"
                                }
                                """.formatted(otherVenueId, m1.getScheduledDate(), tooSoonStart, tooSoonStart.plusMinutes(45))))
                .andExpect(status().isConflict());

        // 2d) Valid manual move to day 3 at 16:00 -> 200 OK
        LocalDate d3 = LocalDate.of(2026, 8, 3);
        mockMvc.perform(patch("/api/tournaments/" + tid8 + "/matches/" + m2.getId() + "/schedule")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "venueId": %d,
                                  "scheduledDate": "%s",
                                  "scheduledStartTime": "16:00",
                                  "scheduledEndTime": "16:45"
                                }
                                """.formatted(venues8.get(0).getId(), d3)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.scheduledDate").value("2026-08-03"))
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));

        // 2e) COMPLETED match cannot be manually edited (409) and is preserved by overwriteScheduled auto-schedule
        m1.setStatus("COMPLETED");
        matchRepository.saveAndFlush(m1);
        LocalDate m1OrigDate = m1.getScheduledDate();
        LocalTime m1OrigStart = m1.getScheduledStartTime();
        Long m1OrigVenue = m1.getVenueId();

        mockMvc.perform(patch("/api/tournaments/" + tid8 + "/matches/" + m1.getId() + "/schedule")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "venueId": %d,
                                  "scheduledDate": "%s",
                                  "scheduledStartTime": "14:00",
                                  "scheduledEndTime": "14:45"
                                }
                                """.formatted(otherVenueId, d3)))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/tournaments/" + tid8 + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + ev8.getId() + ",\"overwriteScheduled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.preservedCompletedCount").value(1));

        Match m1Reloaded = matchRepository.findById(m1.getId()).orElseThrow();
        assertThat(m1Reloaded.getStatus()).isEqualTo("COMPLETED");
        assertThat(m1Reloaded.getScheduledDate()).isEqualTo(m1OrigDate);
        assertThat(m1Reloaded.getScheduledStartTime()).isEqualTo(m1OrigStart);
        assertThat(m1Reloaded.getVenueId()).isEqualTo(m1OrigVenue);

        // 3) 16 teams, 4 venues, 3 days -> GROUP_KNOCKOUT (4 groups x 6 = 24 group + 7 KO = 31 matches)
        Long tid16 = createTournamentWithVenues(
                orgToken, "Cup 16 Đội " + suffix, football.getId(), "GROUP_KNOCKOUT",
                4, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 3), 45, 45, 3);
        TournamentEvent ev16 = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid16).get(0);
        seedApprovedTeams(tid16, ev16.getId(), 16, "FC16");
        runDraw(orgToken, tid16, ev16.getId(), "GROUP_KNOCKOUT", 4);

        mockMvc.perform(post("/api/tournaments/" + tid16 + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + ev16.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(true))
                .andExpect(jsonPath("$.data.scheduledCount").value(31))
                .andExpect(jsonPath("$.data.unscheduledCount").value(0));
    }

    @Test
    void infeasibleScheduleReturnsConflicts_eventIsolationAndConcurrentManualEdits() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        String orgToken = registerUser("org-sched2-" + suffix + "@tourneykit.vn", "BTC Sched 2");
        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();

        // 1) Infeasible schedule: 1 day, 1 venue, narrow window 08:00-10:00 (only 2 slots of 60m) for 6 RR matches
        LocalDate tightDay = LocalDate.of(2026, 10, 10);
        Long tightTid = createTournamentWithVenues(
                orgToken, "Giải Hẹp " + suffix, badminton.getId(), "ROUND_ROBIN",
                1, tightDay, tightDay, 60, 30, 2);
        Tournament tightT = tournamentRepository.findById(tightTid).orElseThrow();
        tightT.setTimeWindowStart(LocalTime.of(8, 0));
        tightT.setTimeWindowEnd(LocalTime.of(10, 0));
        tournamentRepository.saveAndFlush(tightT);

        // Keep only 1 active venue
        List<Venue> tightVenues = venueRepository.findByTournamentIdOrderByIdAsc(tightTid);
        for (int i = 1; i < tightVenues.size(); i++) {
            tightVenues.get(i).setActive(false);
            venueRepository.save(tightVenues.get(i));
        }

        TournamentEvent tightEv = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tightTid).get(0);
        seedApprovedTeams(tightTid, tightEv.getId(), 4, "VĐV");
        runDraw(orgToken, tightTid, tightEv.getId(), "ROUND_ROBIN", 1);

        mockMvc.perform(post("/api/tournaments/" + tightTid + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + tightEv.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(false))
                .andExpect(jsonPath("$.data.unscheduledCount").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.data.conflicts[0].reasonCode").isNotEmpty())
                .andExpect(jsonPath("$.data.conflicts[0].detail").isNotEmpty());

        // 2) Event isolation + cross-event venue protection + concurrent manual edit
        Long multiTid = createTournamentWithVenues(
                orgToken, "Giải 2 Nội Dung " + suffix, badminton.getId(), "KNOCKOUT",
                2, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2), 45, 30, 3);
        TournamentEvent evA = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(multiTid).get(0);
        TournamentEvent evB = eventRepository.save(TournamentEvent.builder()
                .tournamentId(multiTid)
                .eventCode("WOMEN_SINGLES_" + suffix)
                .name("Đơn nữ")
                .participationType(ParticipationType.INDIVIDUAL)
                .minParticipants(1)
                .maxParticipants(1)
                .displayOrder(2)
                .active(true)
                .build());

        seedApprovedTeams(multiTid, evA.getId(), 4, "Nam");
        seedApprovedTeams(multiTid, evB.getId(), 4, "Nu");
        runDraw(orgToken, multiTid, evA.getId(), "KNOCKOUT", 1);
        runDraw(orgToken, multiTid, evB.getId(), "KNOCKOUT", 1);

        // Auto-schedule Event A first
        mockMvc.perform(post("/api/tournaments/" + multiTid + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + evA.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(true));

        List<Match> evAMatchesBefore = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(multiTid, evA.getId());

        // Auto-schedule Event B -> must NOT modify Event A AND must NOT double-book any venue slot of Event A
        mockMvc.perform(post("/api/tournaments/" + multiTid + "/schedule/auto")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":" + evB.getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullyScheduled").value(true));

        List<Match> evAMatchesAfter = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(multiTid, evA.getId());
        for (int i = 0; i < evAMatchesBefore.size(); i++) {
            assertThat(evAMatchesAfter.get(i).getVenueId()).isEqualTo(evAMatchesBefore.get(i).getVenueId());
            assertThat(evAMatchesAfter.get(i).getScheduledStartTime())
                    .isEqualTo(evAMatchesBefore.get(i).getScheduledStartTime());
        }

        // Verify zero venue overlap across Event A + Event B combined
        List<Match> allMulti = matchRepository
                .findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(multiTid);
        for (int i = 0; i < allMulti.size(); i++) {
            for (int j = i + 1; j < allMulti.size(); j++) {
                Match a = allMulti.get(i);
                Match b = allMulti.get(j);
                if (a.getScheduledDate().equals(b.getScheduledDate())
                        && a.getVenueId().equals(b.getVenueId())) {
                    boolean overlap = a.getScheduledStartTime().isBefore(b.getScheduledEndTime())
                            && b.getScheduledStartTime().isBefore(a.getScheduledEndTime());
                    assertThat(overlap)
                            .as("No cross-event venue overlap between %s and %s", a.getMatchCode(), b.getMatchCode())
                            .isFalse();
                }
            }
        }

        // 3) Concurrent manual schedule edits on 2 different matches targeting the SAME venue + time slot
        List<Match> evBMatches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(multiTid, evB.getId());
        Venue targetVenue = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(multiTid).get(0);
        String sameSlotBody = """
                {
                  "venueId": %d,
                  "scheduledDate": "2026-11-05",
                  "scheduledStartTime": "15:00",
                  "scheduledEndTime": "15:45"
                }
                """.formatted(targetVenue.getId());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int idx = 0; idx < 2; idx++) {
            Long matchId = evBMatches.get(idx).getId();
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return mockMvc.perform(patch("/api/tournaments/" + multiTid + "/matches/" + matchId + "/schedule")
                                .header("Authorization", "Bearer " + orgToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(sameSlotBody))
                        .andReturn().getResponse().getStatus();
            }));
        }
        ready.await();
        go.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : futures) {
            statuses.add(f.get());
        }
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    }
}
