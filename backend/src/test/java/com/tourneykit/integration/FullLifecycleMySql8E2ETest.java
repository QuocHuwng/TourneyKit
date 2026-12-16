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
import java.util.List;
import java.util.UUID;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Opt-in Stage B5 Full Lifecycle E2E Verification directly on MySQL 8.0.44
 * (tourneykit_v4v5_empty_test) with Flyway V1-V7 + Hibernate ddl-auto=validate
 * and SQL-level Database Integrity Audit.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL8_VERIFY", matches = "true")
class FullLifecycleMySql8E2ETest {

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
    @Autowired private TeamRepository teamRepository;
    @Autowired private MatchRepository matchRepository;

    private HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) headers.setBearerAuth(token);
        return headers;
    }

    @Test
    void fullLifecycleEndToEnd_onRealMySql8044() throws Exception {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<String> reg = restTemplate.postForEntity(
                "/api/auth/register",
                new HttpEntity<>("""
                        {"email":"b5-mysql8-%s@tourneykit.vn","password":"Password@123","fullName":"BTC B5 MySQL8"}
                        """.formatted(suffix), jsonHeaders(null)),
                String.class);
        assertThat(reg.getStatusCode().value()).isEqualTo(201);
        String token = objectMapper.readTree(reg.getBody()).path("data").path("accessToken").asText();

        Sport football = sportRepository.findByCodeIgnoreCase("FOOTBALL").orElseThrow();
        ResponseEntity<String> tRes = restTemplate.postForEntity(
                "/api/tournaments",
                new HttpEntity<>("""
                        {
                          "title":"B5 MySQL8 Cup %s",
                          "sportId":%d,
                          "visibility":"PUBLIC",
                          "format":"GROUP_KNOCKOUT",
                          "startDate":"2026-12-20",
                          "endDate":"2026-12-22",
                          "matchDurationMinutes":45,
                          "minRestMinutes":30,
                          "maxMatchesPerDay":3,
                          "venueNames":["Sân A","Sân B"]
                        }
                        """.formatted(suffix, football.getId()), jsonHeaders(token)),
                String.class);
        assertThat(tRes.getStatusCode().value()).isEqualTo(201);
        JsonNode tData = objectMapper.readTree(tRes.getBody()).path("data");
        Long tid = tData.path("id").asLong();
        String code = tData.path("code").asText();

        TournamentEvent ev = eventRepository.findByTournamentIdOrderByDisplayOrderAscIdAsc(tid).get(0);
        for (int i = 1; i <= 4; i++) {
            teamRepository.save(Team.builder()
                    .tournamentId(tid).eventId(ev.getId()).entryType(ParticipationType.TEAM)
                    .name("M8B5 FC " + i).captainName("Cap " + i).captainEmail("c" + i + "@m8b5.vn")
                    .registrationStatus("APPROVED").build());
        }

        // Draw GROUP_KNOCKOUT (2 groups of 2 + 1 final = 3 matches)
        ResponseEntity<String> drawRes = restTemplate.postForEntity(
                "/api/tournaments/" + tid + "/draw",
                new HttpEntity<>("""
                        {"eventId":%d,"drawFormat":"GROUP_KNOCKOUT","groupCount":2,"qualifiersPerGroup":1,"randomSeed":"M8-B5-%s"}
                        """.formatted(ev.getId(), suffix), jsonHeaders(token)),
                String.class);
        assertThat(drawRes.getStatusCode().value()).isEqualTo(200);

        // Auto-schedule all 3 matches
        ResponseEntity<String> autoRes = restTemplate.postForEntity(
                "/api/tournaments/" + tid + "/schedule/auto",
                new HttpEntity<>("{\"eventId\":" + ev.getId() + "}", jsonHeaders(token)),
                String.class);
        assertThat(autoRes.getStatusCode().value()).isEqualTo(200);
        assertThat(objectMapper.readTree(autoRes.getBody()).path("data").path("fullyScheduled").asBoolean()).isTrue();

        // Confirm both group matches -> verify standings & public standings
        List<Match> matches = matchRepository
                .findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tid, ev.getId());
        List<Match> groupMatches = matches.stream().filter(m -> m.getGroupId() != null).toList();
        assertThat(groupMatches).hasSize(2);

        for (Match gm : groupMatches) {
            ResponseEntity<String> sub = restTemplate.postForEntity(
                    "/api/tournaments/" + tid + "/matches/" + gm.getId() + "/result",
                    new HttpEntity<>("{\"scoreA\":2,\"scoreB\":1}", jsonHeaders(token)),
                    String.class);
            assertThat(sub.getStatusCode().value()).isEqualTo(201);
            ResponseEntity<String> conf = restTemplate.postForEntity(
                    "/api/tournaments/" + tid + "/matches/" + gm.getId() + "/result/confirm",
                    new HttpEntity<>(jsonHeaders(token)),
                    String.class);
            assertThat(conf.getStatusCode().value()).isEqualTo(200);
        }

        ResponseEntity<String> pubStandings = restTemplate.getForEntity(
                "/api/public/tournaments/" + code + "/standings?eventId=" + ev.getId(), String.class);
        assertThat(pubStandings.getStatusCode().value()).isEqualTo(200);
        JsonNode groups = objectMapper.readTree(pubStandings.getBody()).path("data").path("groups");
        assertThat(groups.size()).isEqualTo(2);
        assertThat(groups.get(0).path("rows").get(0).path("points").asInt()).isEqualTo(3);

        // Verify re-draw is blocked (409) after COMPLETED matches exist
        ResponseEntity<String> redrawBlocked = restTemplate.postForEntity(
                "/api/tournaments/" + tid + "/draw",
                new HttpEntity<>("""
                        {"eventId":%d,"drawFormat":"GROUP_KNOCKOUT","groupCount":2,"qualifiersPerGroup":1}
                        """.formatted(ev.getId()), jsonHeaders(token)),
                String.class);
        assertThat(redrawBlocked.getStatusCode().value()).isEqualTo(409);

        // Mark tournament COMPLETED
        ResponseEntity<String> comp = restTemplate.exchange(
                "/api/tournaments/" + tid + "/settings",
                HttpMethod.PATCH,
                new HttpEntity<>("{\"status\":\"COMPLETED\"}", jsonHeaders(token)),
                String.class);
        assertThat(comp.getStatusCode().value()).isEqualTo(200);

        // Direct MySQL 8 SQL Integrity Audit
        Integer confirmedRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM results r JOIN matches m ON r.match_id = m.id "
                        + "WHERE m.tournament_id = ? AND r.result_status = 'CONFIRMED' "
                        + "AND r.confirmed_by IS NOT NULL AND r.confirmed_at IS NOT NULL",
                Integer.class, tid);
        Integer drawHistRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM draw_history WHERE tournament_id = ?",
                Integer.class, tid);
        Integer auditRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM audit_logs WHERE tournament_id = ?",
                Integer.class, tid);

        assertThat(confirmedRows).isEqualTo(2);
        assertThat(drawHistRows).isEqualTo(1);
        assertThat(auditRows).isGreaterThanOrEqualTo(6);

        System.out.println("[B5-MYSQL8-E2E-PASS] tid=" + tid + ", code=" + code
                + ", confirmed=" + confirmedRows + ", drawHistory=" + drawHistRows + ", auditLogs=" + auditRows);
    }
}
