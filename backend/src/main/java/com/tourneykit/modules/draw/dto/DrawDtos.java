package com.tourneykit.modules.draw.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

public final class DrawDtos {

    private DrawDtos() {}

    public record ExecuteDrawRequest(
            Long eventId,
            String drawFormat,
            @Min(value = 1, message = "Số bảng phải >= 1")
            @Max(value = 16, message = "Số bảng tối đa là 16")
            Integer groupCount,
            @Min(value = 1, message = "Số đội đi tiếp mỗi bảng phải >= 1")
            @Max(value = 8, message = "Số đội đi tiếp mỗi bảng tối đa là 8")
            Integer qualifiersPerGroup,
            @Size(max = 100, message = "Random seed tối đa 100 ký tự")
            String randomSeed,
            Map<Long, Integer> teamSeeds,
            @Size(max = 300, message = "Ghi chú tối đa 300 ký tự")
            String note
    ) {}

    public record DrawTeamDto(
            Long teamId,
            String teamName,
            Integer seedNumber,
            Long groupId,
            String groupName
    ) {}

    public record DrawGroupDto(
            Long groupId,
            String groupName,
            int displayOrder,
            List<DrawTeamDto> teams
    ) {}

    public record DrawRevealStepDto(
            int stepOrder,
            String groupName,
            int slotNumber,
            Long teamId,
            String teamName,
            Integer seedNumber
    ) {}

    public record StageDto(
            Long id,
            Long tournamentId,
            Long eventId,
            String name,
            String stageType,
            int stageOrder
    ) {}

    public record MatchDto(
            Long id,
            Long tournamentId,
            Long eventId,
            Long stageId,
            String stageType,
            Long groupId,
            String groupName,
            String matchCode,
            int roundNumber,
            int matchOrder,
            Long teamAId,
            String teamAName,
            Long teamBId,
            String teamBName,
            Long venueId,
            LocalDate scheduledDate,
            LocalTime scheduledStartTime,
            LocalTime scheduledEndTime,
            String status,
            Long nextMatchId,
            String nextMatchSlot,
            boolean bye
    ) {}

    public record ExecuteDrawResponse(
            Long drawHistoryId,
            Long tournamentId,
            Long eventId,
            String drawFormat,
            String randomSeed,
            String algorithmVersion,
            boolean reDraw,
            List<DrawGroupDto> groups,
            List<DrawRevealStepDto> revealSteps,
            List<StageDto> stages,
            List<MatchDto> matches,
            Instant drawnAt
    ) {}

    public record DrawHistoryResponse(
            Long id,
            Long tournamentId,
            Long eventId,
            String drawType,
            String randomSeed,
            Map<String, Object> inputSnapshot,
            Map<String, Object> resultSnapshot,
            Long drawnBy,
            Instant drawnAt,
            String note
    ) {}
}
