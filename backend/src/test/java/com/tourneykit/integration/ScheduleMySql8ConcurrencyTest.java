package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import java.time.LocalDate;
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
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Opt-in real MySQL 8.0.44 HTTP Concurrency Verification for Stage B3 (Schedule Management).
 * Runs ONLY when RUN_MYSQL8_VERIFY=true against isolated test DB (tourneykit_v4v5_empty_test).
 * Verifies PESSIMISTIC_WRITE + Isolation.READ_COMMITTED prevents concurrent venue double-booking.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL8_VERIFY", matches = "true")
class ScheduleMySql8ConcurrencyTest {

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
    @Autowired private SportRepository sportRepository;
    @Autowired private TournamentEventRepository eventRepository;
    @Autowired private VenueRepository venueRepository;
    @Autowired private TeamRepository teamRepository;
    @Autowired private MatchRepository matchRepository;

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
    }

    @Test
    void concurrentManualScheduleEditsOnSameVenueSlot_fiveRoundsMySql8() throws Exception {
        // Ensure JDK HttpClient supports HTTP PATCH cleanly
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String email = "sched-mysql8-" + suffix + "@tourneykit.vn";
        ResponseEntity<String> regRes = restTemplate.postForEntity(
                "/api/auth/register",
                new HttpEntity<>("""
                        {"email":"%s","password":"Password@123","fullName":"MySQL8 BTC"}
                        """.formatted(email), jsonHeaders(null)),
                String.class);
        assertThat(regRes.getStatusCode().value()).isEqualTo(201);
        String token = objectMapper.readTree(regRes.getBody()).path("data").path("accessToken").asText();

        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();
        ResponseEntity<String> tourRes = restTemplate.postForEntity(
                "/api/tournaments",
                new HttpEntity<>("""
                        {
                          "title":"MySQL8 Concurrency Sched %s",
                          "sportId":%d,
                          "visibility":"PUBLIC",
                          "format":"KNOCKOUT",
                          "startDate":"2026-12-01",
                          "endDate":"2026-12-05",
                          "matchDurationMinutes":45,
                          "minRestMinutes":30,
                          "maxMatchesPerDay":3
                        }
                        """.formatted(suffix, football.getId()), jsonHeaders(token)),
                String.class);
        assertThat(tourRes.getStatusCode().value()).isEqualTo(201);
        Long tid = objectMapper.readTree(tourRes.getBody()).path("data").path("id").asLong();

        TournamentEvent ev = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid).get(0);
        Venue venue = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(tid).get(0);

        for (int i = 1; i <= 4; i++) {
            teamRepository.save(Team.builder()
                    .tournamentId(tid)
                    .eventId(ev.getId())
                    .entryType(ParticipationType.TEAM)
                    .name("MySQL8 Team " + i + "-" + suffix)
                    .captainName("Cap " + i)
                    .captainEmail("cap" + i + "@mysql8.vn")
                    .registrationStatus("APPROVED")
                    .build());
        }

        ResponseEntity<String> drawRes = restTemplate.postForEntity(
                "/api/tournaments/" + tid + "/draw",
                new HttpEntity<>("""
                        {"eventId":%d,"drawFormat":"KNOCKOUT","randomSeed":"MYSQL8-B3-%s"}
                        """.formatted(ev.getId(), suffix), jsonHeaders(token)),
                String.class);
        assertThat(drawRes.getStatusCode().value()).isEqualTo(200);

        List<Match> matches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, ev.getId());
        assertThat(matches.size()).isGreaterThanOrEqualTo(2);
        Long match1Id = matches.get(0).getId();
        Long match2Id = matches.get(1).getId();

        for (int round = 1; round <= CONCURRENCY_ROUNDS; round++) {
            LocalDate targetDate = LocalDate.of(2026, 12, 10).plusDays(round);
            String payload = """
                    {
                      "venueId": %d,
                      "scheduledDate": "%s",
                      "scheduledStartTime": "10:00",
                      "scheduledEndTime": "10:45"
                    }
                    """.formatted(venue.getId(), targetDate);

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();

            for (Long mId : List.of(match1Id, match2Id)) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    ResponseEntity<String> r = restTemplate.exchange(
                            "/api/tournaments/" + tid + "/matches/" + mId + "/schedule",
                            HttpMethod.PATCH,
                            new HttpEntity<>(payload, jsonHeaders(token)),
                            String.class);
                    return r.getStatusCode().value();
                }));
            }

            ready.await();
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> f : futures) {
                statuses.add(f.get());
            }
            pool.shutdown();

            System.out.println("[B3-MYSQL8-CONCURRENCY] Round " + round + " statuses=" + statuses);
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);

            // Verify DB has at most 1 match on (venue, targetDate, 10:00)
            List<Match> after = matchRepository
                    .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, ev.getId());
            long countOnSlot = after.stream()
                    .filter(m -> targetDate.equals(m.getScheduledDate()) && venue.getId().equals(m.getVenueId()))
                    .count();
            assertThat(countOnSlot).isEqualTo(1L);
        }
    }
}
