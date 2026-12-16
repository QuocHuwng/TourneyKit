package com.tourneykit.modules.match.generator;

import com.tourneykit.modules.draw.engine.DrawGroupResult;
import com.tourneykit.modules.draw.engine.DrawTeamInput;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Pure Java match generator supporting Round-Robin (Circle Method),
 * Single-Elimination Knockout (with BYE handling), and Group + Knockout (F04).
 */
@Component
public class MatchGenerator {

    public List<GeneratedMatch> generateRoundRobin(List<DrawTeamInput> teams, String groupName, String codePrefix) {
        if (teams == null || teams.size() < 2) {
            throw new IllegalArgumentException("Vòng tròn cần ít nhất 2 đội");
        }
        List<DrawTeamInput> pool = new ArrayList<>(teams);
        if (pool.size() % 2 != 0) {
            pool.add(null); // virtual BYE slot
        }

        int n = pool.size();
        int totalRounds = n - 1;
        int half = n / 2;

        List<GeneratedMatch> result = new ArrayList<>();
        int matchCounter = 1;

        for (int round = 1; round <= totalRounds; round++) {
            for (int i = 0; i < half; i++) {
                DrawTeamInput home = pool.get(i);
                DrawTeamInput away = pool.get(n - 1 - i);
                if (home == null || away == null) {
                    continue; // skip BYE pairing
                }
                // Alternate home/away for fairness on even rounds
                if (round % 2 == 0 && i == 0) {
                    DrawTeamInput tmp = home;
                    home = away;
                    away = tmp;
                }
                result.add(new GeneratedMatch(
                        codePrefix + matchCounter,
                        groupName == null ? "LEAGUE" : "GROUP",
                        groupName,
                        "Vòng " + round,
                        round,
                        matchCounter,
                        home.teamId(),
                        home.teamName(),
                        away.teamId(),
                        away.teamName(),
                        false,
                        null,
                        null
                ));
                matchCounter++;
            }

            // Rotate all elements except index 0 (Circle Method)
            DrawTeamInput last = pool.remove(n - 1);
            pool.add(1, last);
        }
        return List.copyOf(result);
    }

    public List<GeneratedMatch> generateKnockout(List<DrawTeamInput> orderedTeams, String codePrefix) {
        if (orderedTeams == null || orderedTeams.size() < 2) {
            throw new IllegalArgumentException("Loại trực tiếp cần ít nhất 2 đội");
        }
        int n = orderedTeams.size();
        int bracketSize = nextPowerOfTwo(n);
        int totalRounds = Integer.numberOfTrailingZeros(bracketSize);
        int firstRoundMatchCount = bracketSize / 2;

        // Build round codes first so every match knows its nextMatchCode
        List<List<String>> roundCodes = new ArrayList<>();
        int seq = 1;
        for (int r = 1; r <= totalRounds; r++) {
            int count = bracketSize >> r;
            List<String> codes = new ArrayList<>();
            for (int m = 0; m < count; m++) {
                codes.add(codePrefix + seq++);
            }
            roundCodes.add(codes);
        }

        // Distribute teams into Round 1 slots so BYEs go to top slots evenly
        int byeCount = bracketSize - n;
        List<DrawTeamInput> r1TeamA = new ArrayList<>();
        List<DrawTeamInput> r1TeamB = new ArrayList<>();
        int idx = 0;
        for (int m = 0; m < firstRoundMatchCount; m++) {
            r1TeamA.add(orderedTeams.get(idx++));
            if (m < byeCount) {
                r1TeamB.add(null); // BYE
            } else {
                r1TeamB.add(orderedTeams.get(idx++));
            }
        }

        // Track auto-advanced bye winners for Round 2
        DrawTeamInput[] round2AutoA = new DrawTeamInput[Math.max(1, firstRoundMatchCount / 2)];
        DrawTeamInput[] round2AutoB = new DrawTeamInput[Math.max(1, firstRoundMatchCount / 2)];

        List<GeneratedMatch> matches = new ArrayList<>();
        int order = 1;

        for (int r = 1; r <= totalRounds; r++) {
            List<String> currentCodes = roundCodes.get(r - 1);
            List<String> nextCodes = r < totalRounds ? roundCodes.get(r) : null;
            String roundName = resolveKnockoutRoundName(currentCodes.size());

            for (int m = 0; m < currentCodes.size(); m++) {
                String code = currentCodes.get(m);
                String nextCode = nextCodes != null ? nextCodes.get(m / 2) : null;
                String nextSlot = nextCodes != null ? (m % 2 == 0 ? "A" : "B") : null;

                Long teamAId = null;
                String teamALabel = "Thắng " + (r > 1 ? roundCodes.get(r - 2).get(m * 2) : "");
                Long teamBId = null;
                String teamBLabel = "Thắng " + (r > 1 ? roundCodes.get(r - 2).get(m * 2 + 1) : "");
                boolean isBye = false;

                if (r == 1) {
                    DrawTeamInput a = r1TeamA.get(m);
                    DrawTeamInput b = r1TeamB.get(m);
                    teamAId = a.teamId();
                    teamALabel = a.teamName();
                    if (b == null) {
                        isBye = true;
                        teamBLabel = "BYE";
                        if (nextCodes != null) {
                            if (m % 2 == 0) round2AutoA[m / 2] = a;
                            else round2AutoB[m / 2] = a;
                        }
                    } else {
                        teamBId = b.teamId();
                        teamBLabel = b.teamName();
                    }
                } else if (r == 2) {
                    if (round2AutoA[m] != null) {
                        teamAId = round2AutoA[m].teamId();
                        teamALabel = round2AutoA[m].teamName();
                    }
                    if (round2AutoB[m] != null) {
                        teamBId = round2AutoB[m].teamId();
                        teamBLabel = round2AutoB[m].teamName();
                    }
                }

                matches.add(new GeneratedMatch(
                        code,
                        "KNOCKOUT",
                        null,
                        roundName,
                        r,
                        order++,
                        teamAId,
                        teamALabel,
                        teamBId,
                        teamBLabel,
                        isBye,
                        nextCode,
                        nextSlot
                ));
            }
        }
        return List.copyOf(matches);
    }

    public List<GeneratedMatch> generateGroupAndKnockout(List<DrawGroupResult> groups, int qualifiersPerGroup) {
        if (groups == null || groups.size() < 2) {
            throw new IllegalArgumentException("Chia bảng + Knock-out cần ít nhất 2 bảng");
        }
        if (qualifiersPerGroup < 1) {
            throw new IllegalArgumentException("Số đội đi tiếp mỗi bảng phải >= 1");
        }

        List<GeneratedMatch> all = new ArrayList<>();
        // 1. Group stage Round-Robin per group
        for (int g = 0; g < groups.size(); g++) {
            DrawGroupResult grp = groups.get(g);
            String prefix = "G" + (char) ('A' + g) + "-";
            all.addAll(generateRoundRobin(grp.teams(), grp.groupName(), prefix));
        }

        // 2. Cross-group qualifier placeholders for Knockout stage
        List<DrawTeamInput> qualifiers = new ArrayList<>();
        int gCount = groups.size();
        for (int g = 0; g < gCount; g += 2) {
            if (g + 1 < gCount) {
                String g1 = groups.get(g).groupName();
                String g2 = groups.get(g + 1).groupName();
                qualifiers.add(new DrawTeamInput(null, "Nhất " + g1, null));
                qualifiers.add(new DrawTeamInput(null, "Nhì " + g2, null));
                if (qualifiersPerGroup >= 2) {
                    qualifiers.add(new DrawTeamInput(null, "Nhất " + g2, null));
                    qualifiers.add(new DrawTeamInput(null, "Nhì " + g1, null));
                }
            } else {
                String gLast = groups.get(g).groupName();
                for (int q = 1; q <= qualifiersPerGroup; q++) {
                    qualifiers.add(new DrawTeamInput(null, "Hạng " + q + " " + gLast, null));
                }
            }
        }

        all.addAll(generateKnockout(qualifiers, "KO-"));
        return List.copyOf(all);
    }

    private int nextPowerOfTwo(int n) {
        int p = 1;
        while (p < n) {
            p <<= 1;
        }
        return p;
    }

    private String resolveKnockoutRoundName(int matchesInRound) {
        return switch (matchesInRound) {
            case 1 -> "Chung kết";
            case 2 -> "Bán kết";
            case 4 -> "Tứ kết";
            case 8 -> "Vòng 1/8";
            default -> "Vòng " + (matchesInRound * 2) + " đội";
        };
    }
}
