package com.tourneykit.modules.draw.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.springframework.stereotype.Component;

/**
 * Deterministic seeded draw engine (F05 & F08 tie-breaker).
 * Always sorts input teams by teamId before shuffling with a SHA-256 derived PRNG seed
 * so the exact same (randomSeed, groupCount, teams) guarantees 100% reproducible results.
 */
@Component
public class SeededDrawEngine {

    public DrawResult drawGroups(List<DrawTeamInput> inputTeams, int groupCount, String randomSeed) {
        if (inputTeams == null || inputTeams.isEmpty()) {
            throw new IllegalArgumentException("Danh sách đội bốc thăm không được rỗng");
        }
        if (groupCount < 1 || groupCount > inputTeams.size()) {
            throw new IllegalArgumentException("Số bảng phải từ 1 đến " + inputTeams.size());
        }
        if (randomSeed == null || randomSeed.isBlank()) {
            throw new IllegalArgumentException("Random seed không được để trống");
        }

        // 1. Canonical sort by teamId ascending so input list order never affects output
        List<DrawTeamInput> canonical = new ArrayList<>(inputTeams);
        canonical.sort(Comparator.comparing(DrawTeamInput::teamId));

        Random prng = new Random(deriveLongSeed(randomSeed));

        // 2. Separate seeded vs unseeded teams
        List<DrawTeamInput> seeded = new ArrayList<>();
        List<DrawTeamInput> unseeded = new ArrayList<>();
        for (DrawTeamInput t : canonical) {
            if (t.seedNumber() != null) {
                seeded.add(t);
            } else {
                unseeded.add(t);
            }
        }
        seeded.sort(Comparator.comparingInt(DrawTeamInput::seedNumber)
                .thenComparing(DrawTeamInput::teamId));

        List<List<DrawTeamInput>> buckets = new ArrayList<>();
        List<String> groupNames = new ArrayList<>();
        for (int g = 0; g < groupCount; g++) {
            buckets.add(new ArrayList<>());
            groupNames.add("Bảng " + (char) ('A' + g));
        }

        List<DrawResult.DrawStep> revealSteps = new ArrayList<>();
        int stepNo = 1;

        // 3. Distribute seeded teams pot-by-pot (each pot of size groupCount is shuffled across groups)
        for (int potStart = 0; potStart < seeded.size(); potStart += groupCount) {
            int potEnd = Math.min(seeded.size(), potStart + groupCount);
            List<DrawTeamInput> pot = new ArrayList<>(seeded.subList(potStart, potEnd));
            List<Integer> targetGroupIndices = new ArrayList<>();
            for (int g = 0; g < groupCount; g++) {
                targetGroupIndices.add(g);
            }
            Collections.shuffle(targetGroupIndices, prng);

            for (int i = 0; i < pot.size(); i++) {
                int gIdx = targetGroupIndices.get(i);
                DrawTeamInput team = pot.get(i);
                buckets.get(gIdx).add(team);
                revealSteps.add(new DrawResult.DrawStep(
                        stepNo++, groupNames.get(gIdx), buckets.get(gIdx).size(), team));
            }
        }

        // 4. Shuffle unseeded teams deterministically and fill smallest groups first
        Collections.shuffle(unseeded, prng);
        for (DrawTeamInput team : unseeded) {
            int minSize = buckets.stream().mapToInt(List::size).min().orElse(0);
            List<Integer> candidateGroups = new ArrayList<>();
            for (int g = 0; g < groupCount; g++) {
                if (buckets.get(g).size() == minSize) {
                    candidateGroups.add(g);
                }
            }
            int chosenIdx = candidateGroups.get(prng.nextInt(candidateGroups.size()));
            buckets.get(chosenIdx).add(team);
            revealSteps.add(new DrawResult.DrawStep(
                    stepNo++, groupNames.get(chosenIdx), buckets.get(chosenIdx).size(), team));
        }

        List<DrawGroupResult> groupResults = new ArrayList<>();
        for (int g = 0; g < groupCount; g++) {
            groupResults.add(new DrawGroupResult(groupNames.get(g), List.copyOf(buckets.get(g))));
        }
        return new DrawResult(randomSeed, List.copyOf(groupResults), List.copyOf(revealSteps));
    }

    /**
     * Deterministic tie-breaker draw (F08): returns the exact ranked order of tied teams.
     */
    public List<DrawTeamInput> drawTieBreakerOrder(List<DrawTeamInput> tiedTeams, String randomSeed) {
        if (tiedTeams == null || tiedTeams.size() < 2) {
            throw new IllegalArgumentException("Cần ít nhất 2 đội bằng điểm để bốc thăm phá hòa");
        }
        if (randomSeed == null || randomSeed.isBlank()) {
            throw new IllegalArgumentException("Random seed không được để trống");
        }
        List<DrawTeamInput> canonical = new ArrayList<>(tiedTeams);
        canonical.sort(Comparator.comparing(DrawTeamInput::teamId));
        Collections.shuffle(canonical, new Random(deriveLongSeed(randomSeed)));
        return List.copyOf(canonical);
    }

    private long deriveLongSeed(String seedText) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(seedText.getBytes(StandardCharsets.UTF_8));
            long value = 0L;
            for (int i = 0; i < 8; i++) {
                value = (value << 8) | (hash[i] & 0xffL);
            }
            return value;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
