package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.AthleteInput;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.ContactInput;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.EntrySubmissionInput;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.SubmitRegistrationRequest;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.repository.RegistrationEntryParticipantRepository;
import com.tourneykit.modules.registration.repository.RegistrationEntryRepository;
import com.tourneykit.modules.registration.repository.RegistrationRepository;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.registration.service.DynamicRegistrationService;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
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
class DynamicRegistrationEngineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private RegistrationEntryRepository entryRepository;
    @Autowired private RegistrationEntryParticipantRepository participantRepository;
    @Autowired private DynamicRegistrationService dynamicRegistrationService;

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

    private JsonNode createTournamentBySport(String token, String title, Long sportId) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/tournaments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"%s","sportId":%d,"visibility":"PUBLIC","format":"KNOCKOUT"}
                                """.formatted(title, sportId)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    @Test
    void badmintonMultiEvent_atomicRollback_idempotency_reviewLifecycle_andRbac() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String orgToken = registerUser("bd-org-" + sfx + "@test.vn", "BTC Cầu Lông");
        String playerToken = registerUser("bd-p1-" + sfx + "@test.vn", "Nguyễn Quốc Hưng");
        String otherToken = registerUser("bd-p2-" + sfx + "@test.vn", "Người Ngoài");

        Sport badminton = sportRepository.findByCodeIgnoreCase("BADMINTON").orElseThrow();
        JsonNode tourney = createTournamentBySport(orgToken, "Cầu Lông Multi " + sfx, badminton.getId());
        Long tournamentId = tourney.path("id").asLong();
        String inviteCode = tourney.path("inviteCode").asText();

        // 1. Public registration schema
        JsonNode schema = objectMapper.readTree(mockMvc.perform(
                        get("/api/public/tournaments/" + inviteCode + "/registration-schema"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationOpen").value(true))
                .andExpect(jsonPath("$.data.allowMultiEventRegistration").value(true))
                .andExpect(jsonPath("$.data.usesJerseyNumber").value(false))
                .andReturn().getResponse().getContentAsString()).path("data");

        Long msEventId = null, mdEventId = null, xdEventId = null;
        for (JsonNode ev : schema.path("events")) {
            switch (ev.path("eventCode").asText()) {
                case "MS" -> msEventId = ev.path("id").asLong();
                case "MD" -> mdEventId = ev.path("id").asLong();
                case "XD" -> xdEventId = ev.path("id").asLong();
            }
        }
        assertThat(msEventId).isNotNull();
        assertThat(mdEventId).isNotNull();
        assertThat(xdEventId).isNotNull();

        // 2. Atomic rollback test: MS valid + XD invalid (2 Males in Mixed Doubles) -> 400 and 0 rows created
        String badMultiPayload = """
                {
                  "idempotencyKey": "bad-multi-%s",
                  "contact": {"name":"Nguyễn Quốc Hưng","email":"hung-%s@test.vn","phone":"0901234567"},
                  "primaryAthlete": {
                    "fullName":"Nguyễn Quốc Hưng","email":"hung-%s@test.vn","gender":"MALE",
                    "profileAttributes":{"dominant_hand":"Tay phải","skill_level":"Khá"}
                  },
                  "entries": [
                    {"eventId": %d},
                    {
                      "eventId": %d,
                      "partner": {
                        "fullName":"Trần Minh Khoa","email":"khoa-%s@test.vn","gender":"MALE",
                        "profileAttributes":{"dominant_hand":"Tay trái","skill_level":"Khá"}
                      }
                    }
                  ]
                }
                """.formatted(sfx, sfx, sfx, msEventId, xdEventId, sfx);

        mockMvc.perform(post("/api/tournaments/invite/" + inviteCode + "/registrations")
                        .header("Authorization", "Bearer " + playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badMultiPayload))
                .andExpect(status().isBadRequest());

        assertThat(registrationRepository.existsByTournamentId(tournamentId)).isFalse();

        // 3. Valid Multi-Event submission: MS (INDIVIDUAL) + MD (PAIR) in ONE request
        String validMultiPayload = """
                {
                  "idempotencyKey": "good-multi-%s",
                  "contact": {"name":"Nguyễn Quốc Hưng","email":"hung-%s@test.vn","phone":"0901234567"},
                  "primaryAthlete": {
                    "fullName":"Nguyễn Quốc Hưng","email":"hung-%s@test.vn","gender":"MALE",
                    "profileAttributes":{"dominant_hand":"Tay phải","skill_level":"Khá"}
                  },
                  "entries": [
                    {"eventId": %d},
                    {
                      "eventId": %d,
                      "partner": {
                        "fullName":"Trần Minh Khoa","email":"khoa-%s@test.vn","gender":"MALE",
                        "profileAttributes":{"dominant_hand":"Tay trái","skill_level":"Khá"}
                      }
                    }
                  ]
                }
                """.formatted(sfx, sfx, sfx, msEventId, mdEventId, sfx);

        JsonNode createdReg = objectMapper.readTree(mockMvc.perform(
                        post("/api/tournaments/invite/" + inviteCode + "/registrations")
                                .header("Authorization", "Bearer " + playerToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validMultiPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.entries.length()").value(2))
                .andReturn().getResponse().getContentAsString()).path("data");

        Long regId = createdReg.path("id").asLong();
        Long msEntryId = createdReg.path("entries").get(0).path("id").asLong();
        Long mdEntryId = createdReg.path("entries").get(1).path("id").asLong();

        // 4. Idempotency: re-sending exact same payload returns SAME registrationId, no duplicate rows
        mockMvc.perform(post("/api/tournaments/invite/" + inviteCode + "/registrations")
                        .header("Authorization", "Bearer " + playerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validMultiPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(regId));

        assertThat(registrationRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId)).hasSize(1);

        // 5. Duplicate athlete in same event (MD): another user tries to pair with Trần Minh Khoa -> 409 CONFLICT
        String dupPartnerPayload = """
                {
                  "contact": {"name":"Người Ngoài","email":"other-%s@test.vn"},
                  "primaryAthlete": {
                    "fullName":"Người Ngoài","email":"other-%s@test.vn","gender":"MALE",
                    "profileAttributes":{"dominant_hand":"Tay phải","skill_level":"Phong trào"}
                  },
                  "entries": [
                    {
                      "eventId": %d,
                      "partner": {
                        "fullName":"Trần Minh Khoa","email":"khoa-%s@test.vn","gender":"MALE",
                        "profileAttributes":{"dominant_hand":"Tay trái","skill_level":"Khá"}
                      }
                    }
                  ]
                }
                """.formatted(sfx, sfx, mdEventId, sfx);

        mockMvc.perform(post("/api/tournaments/invite/" + inviteCode + "/registrations")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupPartnerPayload))
                .andExpect(status().isConflict());

        // 6. RBAC: Outsider cannot list or review tournament registrations
        mockMvc.perform(get("/api/tournaments/" + tournamentId + "/registrations")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/tournaments/" + tournamentId + "/registration-entries/" + msEntryId + "/review")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetStatus":"APPROVED"}
                                """))
                .andExpect(status().isForbidden());

        // 7. Organizer reviews: Approve MS -> creates INDIVIDUAL Team + locks snapshot; Reject MD -> releases active_guard
        JsonNode approvedMs = objectMapper.readTree(mockMvc.perform(
                        patch("/api/tournaments/" + tournamentId + "/registration-entries/" + msEntryId + "/review")
                                .header("Authorization", "Bearer " + orgToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"targetStatus":"APPROVED","reviewNote":"Đủ điều kiện"}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.teamId").isNumber())
                .andExpect(jsonPath("$.data.participants[0].snapshotLockedAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString()).path("data");

        Long individualTeamId = approvedMs.path("teamId").asLong();

        // Legacy addPlayer MUST reject INDIVIDUAL competitor team with 400
        mockMvc.perform(post("/api/teams/" + individualTeamId + "/players")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Cầu thủ lậu","jerseyNumber":"9","position":"Tiền đạo","captain":false}
                                """))
                .andExpect(status().isBadRequest());

        // Reject MD -> parent Registration must become PARTIAL_APPROVED and active_guard released
        mockMvc.perform(patch("/api/tournaments/" + tournamentId + "/registration-entries/" + mdEntryId + "/review")
                        .header("Authorization", "Bearer " + orgToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetStatus":"REJECTED","reviewNote":"Thiếu xác nhận đồng đội"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.participants[0].active").value(false));

        mockMvc.perform(get("/api/tournaments/" + tournamentId + "/registrations/" + regId)
                        .header("Authorization", "Bearer " + playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIAL_APPROVED"));

        // Re-approve MD -> restores active_guard, creates separate PAIR Team, parent becomes APPROVED!
        JsonNode reapprovedMd = objectMapper.readTree(mockMvc.perform(
                        patch("/api/tournaments/" + tournamentId + "/registration-entries/" + mdEntryId + "/review")
                                .header("Authorization", "Bearer " + orgToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {"targetStatus":"APPROVED","reviewNote":"Đã bổ sung"}
                                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.teamId").isNumber())
                .andExpect(jsonPath("$.data.participants[0].active").value(true))
                .andReturn().getResponse().getContentAsString()).path("data");

        assertThat(reapprovedMd.path("teamId").asLong()).isNotEqualTo(individualTeamId);

        mockMvc.perform(get("/api/tournaments/" + tournamentId + "/registrations/" + regId)
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // Filter organizer list by eventId & status
        mockMvc.perform(get("/api/tournaments/" + tournamentId + "/registrations")
                        .param("eventId", String.valueOf(msEventId))
                        .param("status", "APPROVED")
                        .header("Authorization", "Bearer " + orgToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void footballTeamRegistration_supportsAnonymousMembers_jerseyRules_andWithdraw() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String orgToken = registerUser("fb-org-" + sfx + "@test.vn", "BTC Bóng Đá");
        String capToken = registerUser("fb-cap-" + sfx + "@test.vn", "Đội Trưởng FC");

        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();
        JsonNode tourney = createTournamentBySport(orgToken, "Bóng Đá " + sfx, football.getId());
        String inviteCode = tourney.path("inviteCode").asText();

        JsonNode schema = objectMapper.readTree(mockMvc.perform(
                        get("/api/public/tournaments/" + inviteCode + "/registration-schema"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.usesJerseyNumber").value(true))
                .andExpect(jsonPath("$.data.jerseyMin").value(1))
                .andReturn().getResponse().getContentAsString()).path("data");
        Long teamEventId = schema.path("events").get(0).path("id").asLong();

        // 5 members: captain has email, 4 members have NO email/phone (ANONYMOUS)
        String teamPayload = """
                {
                  "idempotencyKey": "fb-team-%s",
                  "contact": {"name":"Đội Trưởng FC","email":"fb-cap-%s@test.vn"},
                  "entries": [
                    {
                      "eventId": %d,
                      "team": {"name": "FC Tia Chớp %s", "attributes": {"home_kit_color": "Đỏ"}},
                      "members": [
                        {"fullName":"Đội Trưởng FC","email":"fb-cap-%s@test.vn","role":"CAPTAIN","jerseyNumber":10,"participantAttributes":{"position":"Tiền vệ"}},
                        {"fullName":"Cầu thủ 2","jerseyNumber":1,"participantAttributes":{"position":"Thủ môn"}},
                        {"fullName":"Cầu thủ 3","jerseyNumber":4,"participantAttributes":{"position":"Hậu vệ"}},
                        {"fullName":"Cầu thủ 4","jerseyNumber":7,"participantAttributes":{"position":"Tiền đạo"}},
                        {"fullName":"Cầu thủ 5","jerseyNumber":9,"participantAttributes":{"position":"Tiền đạo"}}
                      ]
                    }
                  ]
                }
                """.formatted(sfx, sfx, teamEventId, sfx, sfx);

        JsonNode reg = objectMapper.readTree(mockMvc.perform(
                        post("/api/tournaments/invite/" + inviteCode + "/registrations")
                                .header("Authorization", "Bearer " + capToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(teamPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.entries[0].teamId").isNumber())
                .andExpect(jsonPath("$.data.entries[0].participants.length()").value(5))
                .andExpect(jsonPath("$.data.entries[0].participants[1].identityType").value("ANONYMOUS"))
                .andReturn().getResponse().getContentAsString()).path("data");

        Long regId = reg.path("id").asLong();
        Long entryId = reg.path("entries").get(0).path("id").asLong();

        // Submitter withdraws own PENDING entry -> status WITHDRAWN & active_guard released
        mockMvc.perform(post("/api/registrations/" + regId + "/entries/" + entryId + "/withdraw")
                        .header("Authorization", "Bearer " + capToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WITHDRAWN"))
                .andExpect(jsonPath("$.data.participants[0].active").value(false));

        assertThat(participantRepository.findByEntryIdOrderByIdAsc(entryId))
                .allSatisfy(p -> assertThat(p.getActiveGuard()).isNull());
    }

    @Test
    void concurrentRegistration_onMaxEntriesOne_allowsExactlyOneWinner() throws Exception {
        String sfx = UUID.randomUUID().toString().substring(0, 8);
        String orgEmail = "conc-org-" + sfx + "@test.vn";
        String u1Email = "conc-u1-" + sfx + "@test.vn";
        String u2Email = "conc-u2-" + sfx + "@test.vn";

        String orgToken = registerUser(orgEmail, "BTC Concurrency");
        registerUser(u1Email, "VĐV 1");
        registerUser(u2Email, "VĐV 2");

        Sport running = sportRepository.findByCodeIgnoreCase("RUNNING").orElseThrow();
        JsonNode tourney = createTournamentBySport(orgToken, "Running Concurrency " + sfx, running.getId());
        Long tournamentId = tourney.path("id").asLong();
        String inviteCode = tourney.path("inviteCode").asText();

        // Limit first event to maxEntries = 1
        var event = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId).getFirst();
        event.setMaxEntries(1);
        eventRepository.save(event);

        SubmitRegistrationRequest req1 = new SubmitRegistrationRequest(
                "conc-1-" + sfx,
                new ContactInput("VĐV 1", u1Email, "0901111111"),
                new AthleteInput("VĐV 1", u1Email, "0901111111", "MALE", null,
                        Map.of("age_group", "18-29", "tshirt_size", "M", "emergency_contact", "0900000001")),
                List.of(new EntrySubmissionInput(event.getId(), null, null, null, null, null, null))
        );
        SubmitRegistrationRequest req2 = new SubmitRegistrationRequest(
                "conc-2-" + sfx,
                new ContactInput("VĐV 2", u2Email, "0902222222"),
                new AthleteInput("VĐV 2", u2Email, "0902222222", "FEMALE", null,
                        Map.of("age_group", "18-29", "tshirt_size", "S", "emergency_contact", "0900000002")),
                List.of(new EntrySubmissionInput(event.getId(), null, null, null, null, null, null))
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger(0);
        AtomicInteger conflicted = new AtomicInteger(0);

        Future<?> f1 = pool.submit(() -> {
            ready.countDown();
            try {
                start.await();
                dynamicRegistrationService.submitRegistration(inviteCode, req1, u1Email);
                succeeded.incrementAndGet();
            } catch (Exception ex) {
                conflicted.incrementAndGet();
            }
        });
        Future<?> f2 = pool.submit(() -> {
            ready.countDown();
            try {
                start.await();
                dynamicRegistrationService.submitRegistration(inviteCode, req2, u2Email);
                succeeded.incrementAndGet();
            } catch (Exception ex) {
                conflicted.incrementAndGet();
            }
        });

        ready.await();
        start.countDown();
        f1.get();
        f2.get();
        pool.shutdown();

        assertThat(succeeded.get()).isEqualTo(1);
        assertThat(conflicted.get()).isEqualTo(1);
        assertThat(entryRepository.countByTournamentIdAndEventIdAndStatusIn(
                tournamentId, event.getId(), List.of(RegistrationEntryStatus.PENDING, RegistrationEntryStatus.APPROVED)))
                .isEqualTo(1L);
    }
}
