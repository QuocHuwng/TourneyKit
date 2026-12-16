package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.repository.RegistrationEntryParticipantRepository;
import com.tourneykit.modules.registration.repository.RegistrationEntryRepository;
import com.tourneykit.modules.registration.repository.RegistrationRepository;
import com.tourneykit.modules.registration.repository.RegistrationUniqueClaimRepository;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.repository.SportRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Opt-in real MySQL 8.0.44 HTTP Concurrency Verification for Stage 4.
 * Runs ONLY when RUN_MYSQL8_VERIFY=true against the isolated test DB
 * (tourneykit_v4v5_empty_test).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL8_VERIFY", matches = "true")
class DynamicRegistrationMySql8ConcurrencyTest {

    private static final int CONCURRENCY_ROUNDS = 5;

    @DynamicPropertySource
    static void registerMySqlProperties(DynamicPropertyRegistry registry) {
        String host = System.getenv().getOrDefault("MYSQL_TEST_HOST", "localhost");
        String port = System.getenv().getOrDefault("MYSQL_TEST_PORT", "3306");
        String dbName = System.getenv().getOrDefault("MYSQL_TEST_DB", "tourneykit_v4v5_empty_test");
        String user = System.getenv("MYSQL_TEST_USER");
        String pass = System.getenv("MYSQL_TEST_PASSWORD");

        registry.add("spring.datasource.url", () ->
                "jdbc:mysql://" + host + ":" + port + "/" + dbName
                        + "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Ho_Chi_Minh&allowPublicKeyRetrieval=true&useSSL=false");
        registry.add("spring.datasource.username", () -> user);
        registry.add("spring.datasource.password", () -> pass);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.mail.username", () -> "");
        registry.add("spring.mail.password", () -> "");
    }

    @Autowired private TestRestTemplate restTemplate;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private RegistrationRepository registrationRepository;
    @Autowired private RegistrationEntryRepository entryRepository;
    @Autowired private RegistrationEntryParticipantRepository participantRepository;
    @Autowired private RegistrationUniqueClaimRepository uniqueClaimRepository;

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    private String registerUser(String email, String fullName) throws Exception {
        String payload = """
                {"email":"%s","password":"Password@123","fullName":"%s"}
                """.formatted(email, fullName);
        ResponseEntity<String> res = restTemplate.postForEntity(
                "/api/auth/register", new HttpEntity<>(payload, jsonHeaders(null)), String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(201);
        return objectMapper.readTree(res.getBody()).path("data").path("accessToken").asText();
    }

    private JsonNode createTournament(String token, String title, Long sportId) throws Exception {
        String payload = """
                {"title":"%s","sportId":%d,"visibility":"PUBLIC","format":"KNOCKOUT"}
                """.formatted(title, sportId);
        ResponseEntity<String> res = restTemplate.postForEntity(
                "/api/tournaments", new HttpEntity<>(payload, jsonHeaders(token)), String.class);
        assertThat(res.getStatusCode().value()).isEqualTo(201);
        return objectMapper.readTree(res.getBody()).path("data");
    }

    private List<Integer> runTwoConcurrentPosts(
            String url, String token1, String payload1, String token2, String payload2) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                ResponseEntity<String> r = restTemplate.exchange(
                        url, HttpMethod.POST, new HttpEntity<>(payload1, jsonHeaders(token1)), String.class);
                return r.getStatusCode().value();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                ResponseEntity<String> r = restTemplate.exchange(
                        url, HttpMethod.POST, new HttpEntity<>(payload2, jsonHeaders(token2)), String.class);
                return r.getStatusCode().value();
            });
            ready.await();
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            statuses.add(f1.get());
            statuses.add(f2.get());
            return statuses;
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void mysql8_concurrentSameAthleteSameEvent_5Rounds_exactlyOne201One409AndZeroOrphans() throws Exception {
        String version = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
        assertThat(version).startsWith("8.0");

        Sport running = sportRepository.findByCodeIgnoreCase("RUNNING").orElseThrow();

        for (int round = 1; round <= CONCURRENCY_ROUNDS; round++) {
            String sfx = "same-" + round + "-" + UUID.randomUUID().toString().substring(0, 6);
            String orgToken = registerUser("m8-org-" + sfx + "@test.vn", "BTC M8 " + round);
            String u1Token = registerUser("m8-u1-" + sfx + "@test.vn", "Submitter 1");
            String u2Token = registerUser("m8-u2-" + sfx + "@test.vn", "Submitter 2");

            JsonNode tourney = createTournament(orgToken, "M8 SameAthlete R" + round + " " + sfx, running.getId());
            Long tournamentId = tourney.path("id").asLong();
            String inviteCode = tourney.path("inviteCode").asText();
            Long eventId = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId)
                    .getFirst().getId();

            String sharedAthleteEmail = "shared-" + sfx + "@test.vn";
            String payload1 = """
                    {
                      "idempotencyKey": "k1-%s",
                      "contact": {"name":"Submitter 1","email":"m8-u1-%s@test.vn"},
                      "primaryAthlete": {
                        "fullName":"VĐV Trùng Nhau","email":"%s","gender":"MALE",
                        "profileAttributes":{"age_group":"18-29","tshirt_size":"M","emergency_contact":"0901111111"}
                      },
                      "entries": [{"eventId": %d}]
                    }
                    """.formatted(sfx, sfx, sharedAthleteEmail, eventId);

            String payload2 = """
                    {
                      "idempotencyKey": "k2-%s",
                      "contact": {"name":"Submitter 2","email":"m8-u2-%s@test.vn"},
                      "primaryAthlete": {
                        "fullName":"VĐV Trùng Nhau","email":"%s","gender":"MALE",
                        "profileAttributes":{"age_group":"18-29","tshirt_size":"M","emergency_contact":"0902222222"}
                      },
                      "entries": [{"eventId": %d}]
                    }
                    """.formatted(sfx, sfx, sharedAthleteEmail, eventId);

            List<Integer> statuses = runTwoConcurrentPosts(
                    "/api/tournaments/invite/" + inviteCode + "/registrations",
                    u1Token, payload1, u2Token, payload2);

            assertThat(statuses).as("Round %d HTTP statuses", round)
                    .containsExactlyInAnyOrder(201, 409);

            // Verify zero orphan records in MySQL 8
            assertThat(registrationRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId))
                    .as("Round %d registrations count", round).hasSize(1);
            assertThat(entryRepository.countByTournamentIdAndEventIdAndStatusIn(
                    tournamentId, eventId, List.of(RegistrationEntryStatus.PENDING, RegistrationEntryStatus.APPROVED)))
                    .as("Round %d active entries count", round).isEqualTo(1L);
            Integer totalEntries = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM registration_entries WHERE tournament_id = ?", Integer.class, tournamentId);
            Integer totalParticipants = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM registration_entry_participants WHERE tournament_id = ?", Integer.class, tournamentId);
            Integer totalClaims = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM registration_unique_claims WHERE tournament_id = ?", Integer.class, tournamentId);

            assertThat(totalEntries).as("Round %d total entries (no orphans)", round).isEqualTo(1);
            assertThat(totalParticipants).as("Round %d total participants (no orphans)", round).isEqualTo(1);
            assertThat(totalClaims).as("Round %d total claims (no orphans)", round).isEqualTo(0);
        }
    }

    @Test
    void mysql8_concurrentMaxEntriesOne_5Rounds_exactlyOne201One409AndZeroOrphans() throws Exception {
        Sport running = sportRepository.findByCodeIgnoreCase("RUNNING").orElseThrow();

        for (int round = 1; round <= CONCURRENCY_ROUNDS; round++) {
            String sfx = "cap-" + round + "-" + UUID.randomUUID().toString().substring(0, 6);
            String orgToken = registerUser("m8-corg-" + sfx + "@test.vn", "BTC Cap " + round);
            String u1Token = registerUser("m8-cu1-" + sfx + "@test.vn", "Runner 1");
            String u2Token = registerUser("m8-cu2-" + sfx + "@test.vn", "Runner 2");

            JsonNode tourney = createTournament(orgToken, "M8 MaxEntries1 R" + round + " " + sfx, running.getId());
            Long tournamentId = tourney.path("id").asLong();
            String inviteCode = tourney.path("inviteCode").asText();

            var event = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tournamentId).getFirst();
            event.setMaxEntries(1);
            eventRepository.save(event);

            String payload1 = """
                    {
                      "idempotencyKey": "c1-%s",
                      "contact": {"name":"Runner 1","email":"m8-cu1-%s@test.vn"},
                      "primaryAthlete": {
                        "fullName":"Runner 1","email":"r1-%s@test.vn","gender":"MALE",
                        "profileAttributes":{"age_group":"18-29","tshirt_size":"M","emergency_contact":"0901111111"}
                      },
                      "entries": [{"eventId": %d}]
                    }
                    """.formatted(sfx, sfx, sfx, event.getId());

            String payload2 = """
                    {
                      "idempotencyKey": "c2-%s",
                      "contact": {"name":"Runner 2","email":"m8-cu2-%s@test.vn"},
                      "primaryAthlete": {
                        "fullName":"Runner 2","email":"r2-%s@test.vn","gender":"FEMALE",
                        "profileAttributes":{"age_group":"18-29","tshirt_size":"S","emergency_contact":"0902222222"}
                      },
                      "entries": [{"eventId": %d}]
                    }
                    """.formatted(sfx, sfx, sfx, event.getId());

            List<Integer> statuses = runTwoConcurrentPosts(
                    "/api/tournaments/invite/" + inviteCode + "/registrations",
                    u1Token, payload1, u2Token, payload2);

            assertThat(statuses).as("Round %d HTTP statuses", round)
                    .containsExactlyInAnyOrder(201, 409);

            // Verify zero orphan records in MySQL 8
            assertThat(registrationRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId))
                    .as("Round %d registrations count", round).hasSize(1);
            assertThat(entryRepository.countByTournamentIdAndEventIdAndStatusIn(
                    tournamentId, event.getId(), List.of(RegistrationEntryStatus.PENDING, RegistrationEntryStatus.APPROVED)))
                    .as("Round %d active entries count", round).isEqualTo(1L);
            Integer totalEntries = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM registration_entries WHERE tournament_id = ?", Integer.class, tournamentId);
            Integer totalParticipants = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM registration_entry_participants WHERE tournament_id = ?", Integer.class, tournamentId);
            Integer totalClaims = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM registration_unique_claims WHERE tournament_id = ?", Integer.class, tournamentId);

            assertThat(totalEntries).as("Round %d total entries (no orphans)", round).isEqualTo(1);
            assertThat(totalParticipants).as("Round %d total participants (no orphans)", round).isEqualTo(1);
            assertThat(totalClaims).as("Round %d total claims (no orphans)", round).isEqualTo(0);
        }
    }
}
