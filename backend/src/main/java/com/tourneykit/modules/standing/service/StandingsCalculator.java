package com.tourneykit.modules.standing.service;

import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.match.service.MatchResultService;
import com.tourneykit.modules.standing.dto.StandingsDtos.RankingRuleDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.StandingRowDto;
import com.tourneykit.modules.team.entity.Team;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Pure, deterministic standings engine driven strictly by ranking_rules
 * and CONFIRMED match results only.
 */
@Component
public class StandingsCalculator {

    private static final class MutableStats {
        final Long teamId;
        final String teamName;
        int played;
        int won;
        int drawn;
        int lost;
        int goalsFor;
        int goalsAgainst;
        int points;

        MutableStats(Long teamId, String teamName) {
            this.teamId = teamId;
            this.teamName = teamName;
        }

        int goalDiff() {
            return goalsFor - goalsAgainst;
        }
    }

    private static final class H2HRecord {
        int points;
        int goalDiff;
        int goalsFor;
    }

    public List<StandingRowDto> calculate(
            List<Team> teams,
            List<Match> matches,
            Map<Long, MatchResult> resultsByMatchId,
            RankingRuleDto rule) {
        Map<Long, MutableStats> statsMap = new LinkedHashMap<>();
        for (Team t : teams) {
            statsMap.put(t.getId(), new MutableStats(t.getId(), t.getName()));
        }

        // Key: "teamId:opponentId" -> stats earned by teamId against opponentId
        Map<String, H2HRecord> h2hMap = new HashMap<>();

        for (Match m : matches) {
            if (m.isBye() || "BYE".equalsIgnoreCase(m.getStatus())) {
                continue;
            }
            if (!"COMPLETED".equalsIgnoreCase(m.getStatus())) {
                continue;
            }
            MatchResult r = resultsByMatchId.get(m.getId());
            if (r == null || !MatchResultService.STATUS_CONFIRMED.equalsIgnoreCase(r.getResultStatus())) {
                continue;
            }
            if (m.getTeamAId() == null || m.getTeamBId() == null) {
                continue;
            }

            MutableStats stA = statsMap.get(m.getTeamAId());
            MutableStats stB = statsMap.get(m.getTeamBId());
            if (stA == null || stB == null) {
                continue;
            }

            stA.played++;
            stB.played++;
            stA.goalsFor += r.getScoreA();
            stA.goalsAgainst += r.getScoreB();
            stB.goalsFor += r.getScoreB();
            stB.goalsAgainst += r.getScoreA();

            int ptsA;
            int ptsB;
            if (r.getWinnerTeamId() != null && r.getWinnerTeamId().equals(m.getTeamAId())) {
                stA.won++;
                stB.lost++;
                ptsA = rule.pointsWin();
                ptsB = rule.pointsLoss();
            } else if (r.getWinnerTeamId() != null && r.getWinnerTeamId().equals(m.getTeamBId())) {
                stB.won++;
                stA.lost++;
                ptsA = rule.pointsLoss();
                ptsB = rule.pointsWin();
            } else {
                stA.drawn++;
                stB.drawn++;
                ptsA = rule.pointsDraw();
                ptsB = rule.pointsDraw();
            }

            stA.points += ptsA;
            stB.points += ptsB;

            recordH2H(h2hMap, m.getTeamAId(), m.getTeamBId(), ptsA, r.getScoreA(), r.getScoreB());
            recordH2H(h2hMap, m.getTeamBId(), m.getTeamAId(), ptsB, r.getScoreB(), r.getScoreA());
        }

        List<String> tieBreakers = (rule.tieBreakerOrder() == null || rule.tieBreakerOrder().isEmpty())
                ? List.of("POINTS", "GOAL_DIFF", "GOALS_FOR", "HEAD_TO_HEAD")
                : rule.tieBreakerOrder();

        List<MutableStats> sorted = new ArrayList<>(statsMap.values());
        sorted.sort((a, b) -> {
            int cmp = compareByRules(a, b, tieBreakers, h2hMap);
            if (cmp != 0) return cmp;
            int nameCmp = a.teamName.compareToIgnoreCase(b.teamName);
            if (nameCmp != 0) return nameCmp;
            return Long.compare(a.teamId, b.teamId);
        });

        List<StandingRowDto> rows = new ArrayList<>(sorted.size());
        for (int i = 0; i < sorted.size(); i++) {
            MutableStats s = sorted.get(i);
            boolean tiedWithPrev = i > 0
                    && compareByRules(sorted.get(i - 1), s, tieBreakers, h2hMap) == 0;
            rows.add(new StandingRowDto(
                    i + 1,
                    s.teamId,
                    s.teamName,
                    s.played,
                    s.won,
                    s.drawn,
                    s.lost,
                    s.goalsFor,
                    s.goalsAgainst,
                    s.goalDiff(),
                    s.points,
                    tiedWithPrev
            ));
        }
        return rows;
    }

    private int compareByRules(
            MutableStats a,
            MutableStats b,
            List<String> tieBreakers,
            Map<String, H2HRecord> h2hMap) {
        for (String criterion : tieBreakers) {
            if (criterion == null) continue;
            int cmp = switch (criterion.trim().toUpperCase()) {
                case "POINTS" -> Integer.compare(b.points, a.points);
                case "GOAL_DIFF", "POINT_DIFF" -> Integer.compare(b.goalDiff(), a.goalDiff());
                case "GOALS_FOR", "POINTS_FOR" -> Integer.compare(b.goalsFor, a.goalsFor);
                case "GOALS_AGAINST", "POINTS_AGAINST" -> Integer.compare(a.goalsAgainst, b.goalsAgainst);
                case "WINS" -> Integer.compare(b.won, a.won);
                case "HEAD_TO_HEAD" -> compareHeadToHead(a.teamId, b.teamId, h2hMap);
                default -> 0;
            };
            if (cmp != 0) return cmp;
        }
        return 0;
    }

    private int compareHeadToHead(Long teamAId, Long teamBId, Map<String, H2HRecord> h2hMap) {
        H2HRecord recA = h2hMap.get(teamAId + ":" + teamBId);
        H2HRecord recB = h2hMap.get(teamBId + ":" + teamAId);
        if (recA == null && recB == null) return 0;
        int ptsA = recA != null ? recA.points : 0;
        int ptsB = recB != null ? recB.points : 0;
        int cmp = Integer.compare(ptsB, ptsA);
        if (cmp != 0) return cmp;
        int gdA = recA != null ? recA.goalDiff : 0;
        int gdB = recB != null ? recB.goalDiff : 0;
        cmp = Integer.compare(gdB, gdA);
        if (cmp != 0) return cmp;
        int gfA = recA != null ? recA.goalsFor : 0;
        int gfB = recB != null ? recB.goalsFor : 0;
        return Integer.compare(gfB, gfA);
    }

    private void recordH2H(
            Map<String, H2HRecord> h2hMap,
            Long teamId,
            Long oppId,
            int pts,
            int gf,
            int ga) {
        H2HRecord rec = h2hMap.computeIfAbsent(teamId + ":" + oppId, k -> new H2HRecord());
        rec.points += pts;
        rec.goalDiff += (gf - ga);
        rec.goalsFor += gf;
    }
}
