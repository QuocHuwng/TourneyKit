package com.tourneykit.modules.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class AiAssistantDtos {

    private AiAssistantDtos() {}

    public record AiChatRequest(
            @NotBlank(message = "Câu hỏi không được để trống")
            @Size(max = 2000, message = "Câu hỏi không vượt quá 2000 ký tự")
            String question,
            Long eventId
    ) {}

    public record AiChatResponse(
            String answer,
            String roleScope,
            String providerMode,
            boolean cacheHit,
            int promptTokens,
            int completionTokens,
            List<String> dataSources
    ) {}

    public record ConflictInputItem(
            Long matchId,
            String matchCode,
            String reasonCode,
            String detail
    ) {}

    public record ExplainConflictsRequest(
            Long eventId,
            List<ConflictInputItem> conflicts
    ) {}

    public record ConflictSuggestionDto(
            Long matchId,
            String matchCode,
            Long venueId,
            String venueName,
            LocalDate scheduledDate,
            LocalTime scheduledStartTime,
            LocalTime scheduledEndTime,
            String title,
            String reason
    ) {}

    public record ExplainConflictsResponse(
            Long tournamentId,
            Long eventId,
            int conflictCount,
            String explanation,
            String providerMode,
            boolean cacheHit,
            int promptTokens,
            int completionTokens,
            List<ConflictSuggestionDto> verifiedSuggestions
    ) {}
}
