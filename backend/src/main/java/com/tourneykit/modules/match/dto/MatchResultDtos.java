package com.tourneykit.modules.match.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class MatchResultDtos {

    private MatchResultDtos() {}

    public record SetScoreDto(
            @Min(value = 1, message = "Số thứ tự set phải >= 1")
            int setNumber,
            @Min(value = 0, message = "Điểm set đội A không được âm")
            int scoreA,
            @Min(value = 0, message = "Điểm set đội B không được âm")
            int scoreB
    ) {}

    public record MatchResultRequest(
            @NotNull(message = "Điểm đội A không được để trống")
            @Min(value = 0, message = "Điểm đội A không được âm")
            Integer scoreA,
            @NotNull(message = "Điểm đội B không được để trống")
            @Min(value = 0, message = "Điểm đội B không được âm")
            Integer scoreB,
            @Min(value = 0, message = "Điểm penalty đội A không được âm")
            Integer penaltyScoreA,
            @Min(value = 0, message = "Điểm penalty đội B không được âm")
            Integer penaltyScoreB,
            @Valid
            List<SetScoreDto> setScores,
            String outcomeType,
            Long winnerTeamId,
            @Size(max = 300, message = "Ghi chú không vượt quá 300 ký tự")
            String note
    ) {}

    public record MatchResultResponse(
            Long resultId,
            Long matchId,
            String matchCode,
            Long tournamentId,
            Long eventId,
            Long stageId,
            String stageType,
            String matchStatus,
            String resultStatus,
            Long teamAId,
            String teamAName,
            Long teamBId,
            String teamBName,
            Integer scoreA,
            Integer scoreB,
            Integer penaltyScoreA,
            Integer penaltyScoreB,
            List<SetScoreDto> setScores,
            Long winnerTeamId,
            String winnerTeamName,
            String outcomeType,
            String note,
            Long recordedBy,
            Instant recordedAt,
            Long confirmedBy,
            Instant confirmedAt,
            Long advancedToMatchId,
            String advancedToMatchCode,
            String advancedSlot
    ) {}

    public record MatchWithResultDto(
            Long matchId,
            String matchCode,
            Long eventId,
            String eventName,
            Long stageId,
            String stageType,
            String stageName,
            Long groupId,
            String groupName,
            int roundNumber,
            int matchOrder,
            Long teamAId,
            String teamAName,
            Long teamBId,
            String teamBName,
            Long venueId,
            String venueName,
            LocalDate scheduledDate,
            LocalTime scheduledStartTime,
            LocalTime scheduledEndTime,
            String matchStatus,
            boolean bye,
            Long nextMatchId,
            String nextMatchSlot,
            String resultStatus,
            Integer scoreA,
            Integer scoreB,
            Integer penaltyScoreA,
            Integer penaltyScoreB,
            List<SetScoreDto> setScores,
            Long winnerTeamId,
            String winnerTeamName,
            String outcomeType,
            String note,
            Instant confirmedAt
    ) {}
}
