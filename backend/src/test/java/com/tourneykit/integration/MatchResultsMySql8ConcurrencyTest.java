package com.tourneykit.integration;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Opt-in real MySQL 8.0.44 Verification for Stage B4 (V7 Migration + Concurrent Confirmation + Bracket Advancement).
 * Runs ONLY when RUN_MYSQL8_VERIFY=true against isolated test DB (tourneykit_v4v5_empty_test).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL8_VERIFY", matches = "true")
class MatchResultsMySql8ConcurrencyTest {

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
    @Autowired private TeamRepository teamRepository;
    @Autowired private MatchRepository matchRepository;

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) headers.setBearerAuth(token);
        return headers;
    }

    @Test
    void concurrentConfirmResultAndKnockoutAdvancement_fiveRoundsMySql8() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<String> regRes = restTemplate.postForEntity(
                "/api/auth/register",
                new HttpEntity<>("""
                        {"email":"b4-mysql8-%s@tourneykit.vn","password":"Password@123","fullName":"MySQL8 B4"}
                        """.formatted(suffix), jsonHeaders(null)),
                String.class);
        assertThat(regRes.getStatusCode().value()).isEqualTo(201);
        String token = objectMapper.readTree(regRes.getBody()).path("data").path("accessToken").asText();
        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();

        for (int round = 1; round <= CONCURRENCY_ROUNDS; round++) {
            ResponseEntity<String> tourRes = restTemplate.postForEntity(
                    "/api/tournaments",
                    new HttpEntity<>("""
                            {"title":"B4 MySQL8 R%d %s","sportId":%d,"visibility":"PUBLIC","format":"KNOCKOUT"}
                            """.formatted(round, suffix, football.getId()), jsonHeaders(token)),
                    String.class);
            assertThat(tourRes.getStatusCode().value()).isEqualTo(201);
            Long tid = objectMapper.readTree(tourRes.getBody()).path("data").path("id").asLong();
            TournamentEvent ev = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid).get(0);

            for (int i = 1; i <= 4; i++) {
                teamRepository.save(Team.builder()
                        .tournamentId(tid)
                        .eventId(ev.getId())
                        .entryType(ParticipationType.TEAM)
                        .name("M8R" + round + " Team " + i)
                        .captainName("Cap " + i)
                        .captainEmail("cap" + i + "@m8.vn")
                        .registrationStatus("APPROVED")
                        .build());
            }

            ResponseEntity<String> drawRes = restTemplate.postForEntity(
                    "/api/tournaments/" + tid + "/draw",
                    new HttpEntity<>("""
                            {"eventId":%d,"drawFormat":"KNOCKOUT","randomSeed":"M8-B4-%s-%d"}
                            """.formatted(ev.getId(), suffix, round), jsonHeaders(token)),
                    String.class);
            assertThat(drawRes.getStatusCode().value()).isEqualTo(200);

            Match semi = matchRepository
                    .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, ev.getId())
                    .stream().filter(m -> m.getRoundNumber() == 1).findFirst().orElseThrow();

            ResponseEntity<String> subRes = restTemplate.postForEntity(
                    "/api/tournaments/" + tid + "/matches/" + semi.getId() + "/result",
                    new HttpEntity<>("{\"scoreA\":2,\"scoreB\":1}", jsonHeaders(token)),
                    String.class);
            assertThat(subRes.getStatusCode().value()).isEqualTo(201);

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int t = 0; t < 2; t++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return restTemplate.postForEntity(
                            "/api/tournaments/" + tid + "/matches/" + semi.getId() + "/result/confirm",
                            new HttpEntity<>(jsonHeaders(token)),
                            String.class).getStatusCode().value();
                }));
            }
            ready.await();
            go.countDown();
            List<Integer> statuses = List.of(futures.get(0).get(), futures.get(1).get());
            pool.shutdown();

            System.out.println("[B4-MYSQL8-CONCURRENCY] Round " + round + " statuses=" + statuses);
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);

            Match fin = matchRepository.findById(semi.getNextMatchId()).orElseThrow();
            assertThat(fin.getTeamAId() != null || fin.getTeamBId() != null).isTrue();
        }
    }
}
