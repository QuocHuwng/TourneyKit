package com.tourneykit.modules.sport.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.CreateSportRequest;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.DefaultEventTemplateDto;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportDetailResponse;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportFieldTemplateResponse;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.SportSummaryResponse;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.entity.SportFieldTemplate;
import com.tourneykit.modules.sport.repository.SportFieldTemplateRepository;
import com.tourneykit.modules.sport.repository.SportRepository;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SportCatalogService {

    private final SportRepository sportRepository;
    private final SportFieldTemplateRepository templateRepository;
    private final ObjectMapper objectMapper;

    public List<SportSummaryResponse> listActiveSports() {
        return sportRepository.findByActiveTrueOrderByIdAsc()
                .stream()
                .map(this::toSummary)
                .toList();
    }

    public SportDetailResponse getSportDetail(Long sportId) {
        Sport sport = requireActiveSport(sportId);
        List<SportFieldTemplateResponse> templates = templateRepository
                .findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(sport.getId())
                .stream()
                .map(this::toTemplateResponse)
                .toList();

        return new SportDetailResponse(
                sport.getId(),
                sport.getCode(),
                sport.getName(),
                parseParticipationTypes(sport),
                sport.isAllowMultiEventDefault(),
                sport.isUsesJerseyNumber(),
                sport.getJerseyMin(),
                sport.getJerseyMax(),
                parseDefaultEvents(sport),
                parseJsonMap(sport.getRulesJson()),
                templates,
                sport.isActive()
        );
    }

    public List<ParticipationType> getSupportedParticipationTypes(Long sportId) {
        return parseParticipationTypes(requireActiveSport(sportId));
    }

    public List<SportFieldTemplateResponse> getFieldTemplates(Long sportId, FieldScope scope) {
        Sport sport = requireActiveSport(sportId);
        return templateRepository
                .findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(sport.getId())
                .stream()
                .filter(t -> scope == null || t.getScope() == scope)
                .map(this::toTemplateResponse)
                .toList();
    }

    @Transactional
    public SportDetailResponse createSport(CreateSportRequest req) {
        String code = req.code().trim().toUpperCase();
        if (sportRepository.existsByCodeIgnoreCase(code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã môn thể thao đã tồn tại: " + code);
        }
        if (req.usesJerseyNumber()) {
            if (req.jerseyMin() == null || req.jerseyMax() == null || req.jerseyMin() < 0 || req.jerseyMin() > req.jerseyMax()) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Khoảng số áo (jerseyMin..jerseyMax) không hợp lệ");
            }
        }
        for (DefaultEventTemplateDto ev : req.defaultEvents()) {
            if (!req.supportedParticipationTypes().contains(ev.participationType())) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Nội dung mặc định '" + ev.eventCode() + "' có hình thức tham gia không thuộc môn thể thao");
            }
        }

        Sport saved = sportRepository.save(Sport.builder()
                .code(code)
                .name(req.name().trim())
                .supportedParticipationTypesJson(writeJson(req.supportedParticipationTypes()))
                .allowMultiEventDefault(req.allowMultiEventDefault())
                .usesJerseyNumber(req.usesJerseyNumber())
                .jerseyMin(req.usesJerseyNumber() ? req.jerseyMin() : null)
                .jerseyMax(req.usesJerseyNumber() ? req.jerseyMax() : null)
                .defaultEventsJson(writeJson(req.defaultEvents()))
                .rulesJson(req.rules() != null ? writeJson(req.rules()) : null)
                .active(true)
                .build());

        return getSportDetail(saved.getId());
    }

    public Sport requireActiveSport(Long sportId) {
        Sport sport = sportRepository.findById(sportId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy môn thể thao"));
        if (!sport.isActive()) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Môn thể thao hiện đang tạm ngưng hoạt động");
        }
        return sport;
    }

    public Optional<Sport> findByNameOrCode(String rawSport) {
        if (rawSport == null || rawSport.isBlank()) {
            return Optional.empty();
        }
        String normalized = rawSport.trim().toLowerCase();
        return sportRepository.findByActiveTrueOrderByIdAsc().stream()
                .filter(s -> s.getCode().equalsIgnoreCase(normalized)
                        || s.getName().trim().toLowerCase().equals(normalized))
                .findFirst();
    }

    public List<ParticipationType> parseParticipationTypes(Sport sport) {
        try {
            return objectMapper.readValue(
                    sport.getSupportedParticipationTypesJson(),
                    new TypeReference<List<ParticipationType>>() {}
            );
        } catch (Exception ex) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Cấu hình participation types của môn không hợp lệ");
        }
    }

    public List<DefaultEventTemplateDto> parseDefaultEvents(Sport sport) {
        try {
            return objectMapper.readValue(
                    sport.getDefaultEventsJson(),
                    new TypeReference<List<DefaultEventTemplateDto>>() {}
            );
        } catch (Exception ex) {
            throw new AppException(ErrorCode.INTERNAL_ERROR, "Cấu hình default events của môn không hợp lệ");
        }
    }

    public List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    public Map<String, Object> parseJsonMap(String json) {
        if (json == null || json.isBlank()) return Collections.emptyMap();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }

    public String writeJson(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Không thể tuần tự hóa dữ liệu JSON cấu hình");
        }
    }

    private SportSummaryResponse toSummary(Sport s) {
        return new SportSummaryResponse(
                s.getId(),
                s.getCode(),
                s.getName(),
                parseParticipationTypes(s),
                s.isAllowMultiEventDefault(),
                s.isUsesJerseyNumber(),
                s.getJerseyMin(),
                s.getJerseyMax(),
                s.isActive()
        );
    }

    private SportFieldTemplateResponse toTemplateResponse(SportFieldTemplate t) {
        return new SportFieldTemplateResponse(
                t.getId(),
                t.getSportId(),
                t.getScope(),
                t.getFieldKey(),
                t.getLabel(),
                t.getDataType(),
                t.isRequired(),
                t.getUniqueScope(),
                parseStringList(t.getOptionsJson()),
                parseJsonMap(t.getValidationRulesJson()),
                t.getDisplayOrder(),
                t.isActive()
        );
    }
}
