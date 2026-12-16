package com.tourneykit.modules.sport.dto;

import com.tourneykit.modules.sport.entity.FieldDataType;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.UniqueScope;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

public final class SportCatalogDtos {

    private SportCatalogDtos() {}

    public record SportSummaryResponse(
            Long id,
            String code,
            String name,
            List<ParticipationType> supportedParticipationTypes,
            boolean allowMultiEventDefault,
            boolean usesJerseyNumber,
            Integer jerseyMin,
            Integer jerseyMax,
            boolean active
    ) {}

    public record DefaultEventTemplateDto(
            String eventCode,
            String name,
            ParticipationType participationType,
            GenderRule genderRule,
            int minParticipants,
            int maxParticipants
    ) {}

    public record SportFieldTemplateResponse(
            Long id,
            Long sportId,
            FieldScope scope,
            String fieldKey,
            String label,
            FieldDataType dataType,
            boolean required,
            UniqueScope uniqueScope,
            List<String> options,
            Map<String, Object> validationRules,
            int displayOrder,
            boolean active
    ) {}

    public record SportDetailResponse(
            Long id,
            String code,
            String name,
            List<ParticipationType> supportedParticipationTypes,
            boolean allowMultiEventDefault,
            boolean usesJerseyNumber,
            Integer jerseyMin,
            Integer jerseyMax,
            List<DefaultEventTemplateDto> defaultEvents,
            Map<String, Object> rules,
            List<SportFieldTemplateResponse> fieldTemplates,
            boolean active
    ) {}

    public record CreateSportRequest(
            @NotBlank @Size(max = 40) String code,
            @NotBlank @Size(max = 100) String name,
            @NotEmpty List<ParticipationType> supportedParticipationTypes,
            boolean allowMultiEventDefault,
            boolean usesJerseyNumber,
            Integer jerseyMin,
            Integer jerseyMax,
            @NotEmpty List<DefaultEventTemplateDto> defaultEvents,
            Map<String, Object> rules
    ) {}
}
