package com.tourneykit.modules.standing.dto;

import java.util.List;

public final class StandingsDtos {

    private StandingsDtos() {}

    public record RankingRuleDto(
            int pointsWin,
            int pointsDraw,
            int pointsLoss,
            List<String> tieBreakerOrder
    ) {}

    public record StandingRowDto(
            int rank,
            Long teamId,
            String teamName,
            int played,
            int won,
            int drawn,
            int lost,
            int goalsFor,
            int goalsAgainst,
            int goalDiff,
            int points,
            boolean tiedWithPrevious
    ) {}

    public record GroupStandingDto(
            Long groupId,
            String groupName,
            Long eventId,
            String eventName,
            List<StandingRowDto> rows
    ) {}

    public record TournamentStandingsResponse(
            Long tournamentId,
            Long eventId,
            String eventName,
            Long groupId,
            RankingRuleDto rankingRule,
            List<GroupStandingDto> groups
    ) {}
}
