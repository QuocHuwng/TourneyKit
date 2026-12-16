package com.tourneykit.modules.registration.dto;

import com.tourneykit.modules.sport.entity.FieldDataType;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.UniqueScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public final class TournamentRegConfigDtos {

    private TournamentRegConfigDtos() {}

    public record TournamentEventResponse(
            Long id,
            Long tournamentId,
            String eventCode,
            String name,
            ParticipationType participationType,
            GenderRule genderRule,
            int minParticipants,
            int maxParticipants,
            Integer maxEntries,
            int displayOrder,
            boolean active
    ) {}

    public record TournamentFieldResponse(
            Long id,
            Long tournamentId,
            Long sourceTemplateId,
            FieldScope scope,
            String fieldKey,
            String label,
            FieldDataType dataType,
            boolean required,
            boolean enabled,
            boolean systemLocked,
            UniqueScope uniqueScope,
            List<String> options,
            Map<String, Object> validationRules,
            int displayOrder,
            boolean archived
    ) {}

    public record TournamentRegistrationConfigResponse(
            Long tournamentId,
            Long sportId,
            String sportCode,
            String sportName,
            boolean usesJerseyNumber,
            Integer jerseyMin,
            Integer jerseyMax,
            List<ParticipationType> supportedParticipationTypes,
            boolean allowMultiEventRegistration,
            int maxEventsPerAthlete,
            boolean hasExistingRegistrations,
            List<TournamentEventResponse> events,
            List<TournamentFieldResponse> fields
    ) {}

    public record UpdateTournamentSportConfigRequest(
            @NotNull(message = "sportId không được để trống")
            Long sportId,
            Boolean allowMultiEventRegistration,
            @Min(1) @Max(20)
            Integer maxEventsPerAthlete,
            Boolean autoCloneDefaults
    ) {}

    public record UpsertTournamentEventRequest(
            @NotBlank @Size(max = 40)
            @Pattern(regexp = "^[A-Za-z0-9_-]{2,40}$", message = "Mã nội dung chỉ gồm chữ, số, gạch dưới hoặc gạch ngang")
            String eventCode,
            @NotBlank @Size(max = 120)
            String name,
            @NotNull
            ParticipationType participationType,
            GenderRule genderRule,
            @Min(1) @Max(50)
            Integer minParticipants,
            @Min(1) @Max(50)
            Integer maxParticipants,
            @Min(2) @Max(10000)
            Integer maxEntries,
            Integer displayOrder,
            Boolean active
    ) {}

    public record CreateTournamentFieldRequest(
            @NotNull FieldScope scope,
            @NotBlank @Size(max = 64)
            @Pattern(regexp = "^[a-z][a-z0-9_]{1,63}$", message = "fieldKey phải bắt đầu bằng chữ thường và chỉ gồm a-z, 0-9, _")
            String fieldKey,
            @NotBlank @Size(max = 120)
            String label,
            @NotNull FieldDataType dataType,
            boolean required,
            Boolean enabled,
            UniqueScope uniqueScope,
            List<String> options,
            Map<String, Object> validationRules,
            Integer displayOrder
    ) {}

    public record UpdateTournamentFieldRequest(
            FieldScope scope,
            @NotBlank @Size(max = 120)
            String label,
            FieldDataType dataType,
            Boolean required,
            Boolean enabled,
            UniqueScope uniqueScope,
            List<String> options,
            Map<String, Object> validationRules,
            Integer displayOrder
    ) {}

    public record ToggleFieldRequest(
            @NotNull Boolean enabled
    ) {}

    public record FieldOrderItem(
            @NotNull Long fieldId,
            @NotNull @Min(0) Integer displayOrder
    ) {}

    public record ReorderFieldsRequest(
            @NotEmpty @Valid List<FieldOrderItem> items
    ) {}
}
