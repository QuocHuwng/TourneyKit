package com.tourneykit.modules.registration.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.CreateTournamentFieldRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.FieldOrderItem;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.ReorderFieldsRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentEventResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentFieldResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentRegistrationConfigResponse;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.UpdateTournamentFieldRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.UpdateTournamentSportConfigRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.UpsertTournamentEventRequest;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.registration.repository.RegistrationRepository;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.registration.repository.TournamentRegistrationFieldRepository;
import com.tourneykit.modules.registration.service.TournamentConfigCloneService.CloneSummary;
import com.tourneykit.modules.sport.entity.FieldDataType;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.entity.UniqueScope;
import com.tourneykit.modules.sport.service.SportCatalogService;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TournamentRegistrationConfigService {

    private final TournamentRepository tournamentRepository;
    private final TournamentEventRepository eventRepository;
    private final TournamentRegistrationFieldRepository fieldRepository;
    private final RegistrationRepository registrationRepository;
    private final SportCatalogService sportCatalogService;
    private final TournamentConfigCloneService cloneService;
    private final TournamentAccessGuard accessGuard;
    private final AuditService auditService;

    public TournamentRegistrationConfigResponse getConfig(Long tournamentId, String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Tournament tournament = requireTournament(tournamentId);
        return buildConfigResponse(tournament);
    }

    @Transactional
    public TournamentRegistrationConfigResponse updateSportConfig(
            Long tournamentId, UpdateTournamentSportConfigRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Tournament tournament = requireTournament(tournamentId);
        Sport sport = sportCatalogService.requireActiveSport(req.sportId());

        boolean hasRegistrations = registrationRepository.existsByTournamentId(tournamentId);
        if (hasRegistrations && tournament.getSportId() != null && !Objects.equals(tournament.getSportId(), sport.getId())) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Giải đấu đã có hồ sơ đăng ký, không thể đổi sang môn thể thao khác");
        }

        tournament.setSportId(sport.getId());
        tournament.setSport(sport.getName());
        if (req.allowMultiEventRegistration() != null) {
            tournament.setAllowMultiEventRegistration(req.allowMultiEventRegistration());
        } else {
            tournament.setAllowMultiEventRegistration(sport.isAllowMultiEventDefault());
        }
        if (req.maxEventsPerAthlete() != null) {
            tournament.setMaxEventsPerAthlete(req.maxEventsPerAthlete());
        }
        tournamentRepository.save(tournament);

        if (!Boolean.FALSE.equals(req.autoCloneDefaults())) {
            cloneService.cloneFromSport(tournament, sport, true);
        }

        auditService.record(tournamentId, actor,
                "Cấu hình môn thể thao: " + sport.getName(), "TOURNAMENT", String.valueOf(tournamentId), "INFO");
        return buildConfigResponse(tournament);
    }

    @Transactional
    public CloneSummary triggerAutoClone(Long tournamentId, Long eventId, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Tournament tournament = requireTournament(tournamentId);
        if (tournament.getSportId() == null) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Vui lòng cấu hình môn thể thao trước khi đồng bộ trường mẫu");
        }
        CloneSummary summary;
        if (eventId != null) {
            summary = cloneService.cloneForEvent(tournamentId, eventId);
        } else {
            Sport sport = sportCatalogService.requireActiveSport(tournament.getSportId());
            summary = cloneService.cloneFromSport(tournament, sport, true);
        }
        auditService.record(tournamentId, actor,
                "Đồng bộ cấu hình mẫu từ môn thể thao", "TOURNAMENT", String.valueOf(tournamentId), "INFO");
        return summary;
    }

    @Transactional
    public TournamentEventResponse createEvent(
            Long tournamentId, UpsertTournamentEventRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Tournament tournament = requireTournament(tournamentId);
        validateEventAgainstSport(tournament, req);

        String code = req.eventCode().trim().toUpperCase();
        if (eventRepository.existsByTournamentIdAndEventCodeIgnoreCase(tournamentId, code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã nội dung thi đấu đã tồn tại trong giải: " + code);
        }

        int minP = resolveMinParticipants(req);
        int maxP = resolveMaxParticipants(req, minP);
        TournamentEvent saved = eventRepository.save(TournamentEvent.builder()
                .tournamentId(tournamentId)
                .eventCode(code)
                .name(req.name().trim())
                .participationType(req.participationType())
                .genderRule(req.genderRule() != null ? req.genderRule() : GenderRule.ANY)
                .minParticipants(minP)
                .maxParticipants(maxP)
                .maxEntries(req.maxEntries())
                .displayOrder(req.displayOrder() != null ? req.displayOrder() : 0)
                .active(req.active() == null || req.active())
                .build());

        auditService.record(tournamentId, actor,
                "Thêm nội dung thi đấu: " + saved.getName(), "TOURNAMENT_EVENT", String.valueOf(saved.getId()), "INFO");
        return toEventResponse(saved);
    }

    @Transactional
    public TournamentEventResponse updateEvent(
            Long tournamentId, Long eventId, UpsertTournamentEventRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Tournament tournament = requireTournament(tournamentId);
        validateEventAgainstSport(tournament, req);

        TournamentEvent event = eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy nội dung thi đấu"));

        String code = req.eventCode().trim().toUpperCase();
        if (!event.getEventCode().equalsIgnoreCase(code)
                && eventRepository.existsByTournamentIdAndEventCodeIgnoreCase(tournamentId, code)) {
            throw new AppException(ErrorCode.CONFLICT, "Mã nội dung thi đấu đã tồn tại trong giải: " + code);
        }

        int minP = resolveMinParticipants(req);
        int maxP = resolveMaxParticipants(req, minP);
        event.setEventCode(code);
        event.setName(req.name().trim());
        event.setParticipationType(req.participationType());
        if (req.genderRule() != null) event.setGenderRule(req.genderRule());
        event.setMinParticipants(minP);
        event.setMaxParticipants(maxP);
        event.setMaxEntries(req.maxEntries());
        if (req.displayOrder() != null) event.setDisplayOrder(req.displayOrder());
        if (req.active() != null) event.setActive(req.active());

        TournamentEvent saved = eventRepository.save(event);
        auditService.record(tournamentId, actor,
                "Cập nhật nội dung thi đấu: " + saved.getName(), "TOURNAMENT_EVENT", String.valueOf(saved.getId()), "INFO");
        return toEventResponse(saved);
    }

    @Transactional
    public TournamentFieldResponse createField(
            Long tournamentId, CreateTournamentFieldRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        requireTournament(tournamentId);

        String fieldKey = req.fieldKey().trim().toLowerCase();
        if (fieldRepository.existsByTournamentIdAndScopeAndFieldKeyIgnoreCase(tournamentId, req.scope(), fieldKey)) {
            throw new AppException(ErrorCode.CONFLICT,
                    "Trường '" + fieldKey + "' đã tồn tại trong phạm vi " + req.scope());
        }

        UniqueScope uniqueScope = req.uniqueScope() != null ? req.uniqueScope() : UniqueScope.NONE;
        validateFieldAttributes(req.scope(), req.dataType(), uniqueScope, req.options());

        TournamentRegistrationField saved = fieldRepository.save(TournamentRegistrationField.builder()
                .tournamentId(tournamentId)
                .sourceTemplateId(null)
                .scope(req.scope())
                .fieldKey(fieldKey)
                .label(req.label().trim())
                .dataType(req.dataType())
                .required(req.required())
                .enabled(req.enabled() == null || req.enabled())
                .systemLocked(false)
                .uniqueScope(uniqueScope)
                .optionsJson(req.options() != null ? sportCatalogService.writeJson(req.options()) : null)
                .validationRulesJson(req.validationRules() != null ? sportCatalogService.writeJson(req.validationRules()) : null)
                .displayOrder(req.displayOrder() != null ? req.displayOrder() : 100)
                .archived(false)
                .build());

        auditService.record(tournamentId, actor,
                "Thêm trường đăng ký: " + saved.getLabel(), "REGISTRATION_FIELD", saved.getFieldKey(), "INFO");
        return toFieldResponse(saved);
    }

    @Transactional
    public TournamentFieldResponse updateField(
            Long tournamentId, Long fieldId, UpdateTournamentFieldRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        requireTournament(tournamentId);

        TournamentRegistrationField field = fieldRepository.findByIdAndTournamentId(fieldId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy trường đăng ký"));

        boolean hasRegistrations = registrationRepository.existsByTournamentId(tournamentId);
        FieldScope targetScope = req.scope() != null ? req.scope() : field.getScope();
        FieldDataType targetDataType = req.dataType() != null ? req.dataType() : field.getDataType();
        UniqueScope targetUniqueScope = req.uniqueScope() != null ? req.uniqueScope() : field.getUniqueScope();

        if (hasRegistrations) {
            if (targetDataType != field.getDataType()) {
                throw new AppException(ErrorCode.CONFLICT,
                        "Giải đấu đã có đăng ký, không được đổi kiểu dữ liệu của trường '" + field.getFieldKey() + "'");
            }
            if (targetScope != field.getScope()) {
                throw new AppException(ErrorCode.CONFLICT,
                        "Giải đấu đã có đăng ký, không được đổi phạm vi của trường '" + field.getFieldKey() + "'");
            }
        }

        List<String> targetOptions = req.options() != null
                ? req.options()
                : sportCatalogService.parseStringList(field.getOptionsJson());
        validateFieldAttributes(targetScope, targetDataType, targetUniqueScope, targetOptions);

        field.setScope(targetScope);
        field.setLabel(req.label().trim());
        field.setDataType(targetDataType);
        field.setUniqueScope(targetUniqueScope);
        if (req.required() != null) field.setRequired(req.required());
        if (req.enabled() != null) field.setEnabled(req.enabled());
        if (req.options() != null) field.setOptionsJson(sportCatalogService.writeJson(req.options()));
        if (req.validationRules() != null) field.setValidationRulesJson(sportCatalogService.writeJson(req.validationRules()));
        if (req.displayOrder() != null) field.setDisplayOrder(req.displayOrder());

        TournamentRegistrationField saved = fieldRepository.save(field);
        auditService.record(tournamentId, actor,
                "Cập nhật trường đăng ký: " + saved.getLabel(), "REGISTRATION_FIELD", saved.getFieldKey(), "INFO");
        return toFieldResponse(saved);
    }

    @Transactional
    public TournamentFieldResponse toggleField(
            Long tournamentId, Long fieldId, boolean enabled, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        TournamentRegistrationField field = fieldRepository.findByIdAndTournamentId(fieldId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy trường đăng ký"));
        if (field.isArchived() && enabled) {
            throw new AppException(ErrorCode.CONFLICT, "Không thể bật lại trường đã lưu trữ");
        }
        field.setEnabled(enabled);
        TournamentRegistrationField saved = fieldRepository.save(field);
        auditService.record(tournamentId, actor,
                (enabled ? "Bật" : "Tắt") + " trường đăng ký: " + saved.getLabel(),
                "REGISTRATION_FIELD", saved.getFieldKey(), "INFO");
        return toFieldResponse(saved);
    }

    @Transactional
    public List<TournamentFieldResponse> reorderFields(
            Long tournamentId, ReorderFieldsRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        requireTournament(tournamentId);

        for (FieldOrderItem item : req.items()) {
            TournamentRegistrationField field = fieldRepository.findByIdAndTournamentId(item.fieldId(), tournamentId)
                    .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND,
                            "Không tìm thấy trường đăng ký ID=" + item.fieldId()));
            field.setDisplayOrder(item.displayOrder());
            fieldRepository.save(field);
        }

        auditService.record(tournamentId, actor,
                "Sắp xếp lại thứ tự trường đăng ký", "TOURNAMENT", String.valueOf(tournamentId), "INFO");
        return fieldRepository
                .findByTournamentIdAndArchivedFalseOrderByScopeAscDisplayOrderAscIdAsc(tournamentId)
                .stream()
                .map(this::toFieldResponse)
                .toList();
    }

    @Transactional
    public void deleteOrArchiveField(Long tournamentId, Long fieldId, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        TournamentRegistrationField field = fieldRepository.findByIdAndTournamentId(fieldId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy trường đăng ký"));
        if (field.isSystemLocked()) {
            throw new AppException(ErrorCode.CONFLICT, "Trường hệ thống đang bị khóa, không thể xóa");
        }

        boolean hasRegistrations = registrationRepository.existsByTournamentId(tournamentId);
        if (hasRegistrations) {
            field.setArchived(true);
            field.setEnabled(false);
            fieldRepository.save(field);
            auditService.record(tournamentId, actor,
                    "Lưu trữ trường đăng ký (đã có dữ liệu): " + field.getLabel(),
                    "REGISTRATION_FIELD", field.getFieldKey(), "WARNING");
        } else {
            fieldRepository.delete(field);
            auditService.record(tournamentId, actor,
                    "Xóa trường đăng ký: " + field.getLabel(),
                    "REGISTRATION_FIELD", field.getFieldKey(), "INFO");
        }
    }

    private void validateEventAgainstSport(Tournament tournament, UpsertTournamentEventRequest req) {
        if (tournament.getSportId() != null) {
            Sport sport = sportCatalogService.requireActiveSport(tournament.getSportId());
            List<ParticipationType> supported = sportCatalogService.parseParticipationTypes(sport);
            if (!supported.contains(req.participationType())) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Môn " + sport.getName() + " không hỗ trợ hình thức tham gia " + req.participationType());
            }
        }
    }

    private int resolveMinParticipants(UpsertTournamentEventRequest req) {
        if (req.participationType() == ParticipationType.INDIVIDUAL) return 1;
        if (req.participationType() == ParticipationType.PAIR) return 2;
        return req.minParticipants() != null ? req.minParticipants() : 2;
    }

    private int resolveMaxParticipants(UpsertTournamentEventRequest req, int minParticipants) {
        if (req.participationType() == ParticipationType.INDIVIDUAL) return 1;
        if (req.participationType() == ParticipationType.PAIR) return 2;
        int maxP = req.maxParticipants() != null ? req.maxParticipants() : Math.max(minParticipants, 15);
        if (maxP < minParticipants) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Số thành viên tối đa phải lớn hơn hoặc bằng tối thiểu");
        }
        return maxP;
    }

    private void validateFieldAttributes(
            FieldScope scope, FieldDataType dataType, UniqueScope uniqueScope, List<String> options) {
        boolean requiresOptions = dataType == FieldDataType.SELECT
                || dataType == FieldDataType.MULTI_SELECT
                || dataType == FieldDataType.RADIO;
        if (requiresOptions) {
            List<String> cleanOptions = options == null ? List.of() : options.stream()
                    .filter(o -> o != null && !o.isBlank())
                    .map(String::trim)
                    .distinct()
                    .toList();
            int minOpts = dataType == FieldDataType.RADIO ? 2 : 1;
            if (cleanOptions.size() < minOpts) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Kiểu dữ liệu " + dataType + " yêu cầu ít nhất " + minOpts + " lựa chọn hợp lệ");
            }
        }
        if (uniqueScope != UniqueScope.NONE) {
            if (dataType == FieldDataType.BOOLEAN || dataType == FieldDataType.MULTI_SELECT) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Không hỗ trợ kiểm tra trùng lặp (uniqueScope) cho kiểu dữ liệu " + dataType);
            }
            if (uniqueScope == UniqueScope.TEAM && scope != FieldScope.PARTICIPANT && scope != FieldScope.ATHLETE_PROFILE) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "uniqueScope = TEAM chỉ áp dụng cho phạm vi PARTICIPANT hoặc ATHLETE_PROFILE");
            }
        }
    }

    private Tournament requireTournament(Long tournamentId) {
        return tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));
    }

    private TournamentRegistrationConfigResponse buildConfigResponse(Tournament tournament) {
        Sport sport = tournament.getSportId() != null
                ? sportCatalogService.requireActiveSport(tournament.getSportId())
                : null;
        List<TournamentEventResponse> events = eventRepository
                .findByTournamentIdOrderByDisplayOrderAscIdAsc(tournament.getId())
                .stream()
                .map(this::toEventResponse)
                .toList();
        List<TournamentFieldResponse> fields = fieldRepository
                .findByTournamentIdAndArchivedFalseOrderByScopeAscDisplayOrderAscIdAsc(tournament.getId())
                .stream()
                .map(this::toFieldResponse)
                .toList();

        return new TournamentRegistrationConfigResponse(
                tournament.getId(),
                tournament.getSportId(),
                sport != null ? sport.getCode() : null,
                sport != null ? sport.getName() : tournament.getSport(),
                sport != null && sport.isUsesJerseyNumber(),
                sport != null ? sport.getJerseyMin() : null,
                sport != null ? sport.getJerseyMax() : null,
                sport != null ? sportCatalogService.parseParticipationTypes(sport) : Collections.emptyList(),
                tournament.isAllowMultiEventRegistration(),
                tournament.getMaxEventsPerAthlete(),
                registrationRepository.existsByTournamentId(tournament.getId()),
                events,
                fields
        );
    }

    private TournamentEventResponse toEventResponse(TournamentEvent e) {
        return new TournamentEventResponse(
                e.getId(),
                e.getTournamentId(),
                e.getEventCode(),
                e.getName(),
                e.getParticipationType(),
                e.getGenderRule(),
                e.getMinParticipants(),
                e.getMaxParticipants(),
                e.getMaxEntries(),
                e.getDisplayOrder(),
                e.isActive()
        );
    }

    private TournamentFieldResponse toFieldResponse(TournamentRegistrationField f) {
        return new TournamentFieldResponse(
                f.getId(),
                f.getTournamentId(),
                f.getSourceTemplateId(),
                f.getScope(),
                f.getFieldKey(),
                f.getLabel(),
                f.getDataType(),
                f.isRequired(),
                f.isEnabled(),
                f.isSystemLocked(),
                f.getUniqueScope(),
                sportCatalogService.parseStringList(f.getOptionsJson()),
                sportCatalogService.parseJsonMap(f.getValidationRulesJson()),
                f.getDisplayOrder(),
                f.isArchived()
        );
    }
}
