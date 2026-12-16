package com.tourneykit.modules.registration.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.registration.repository.TournamentRegistrationFieldRepository;
import com.tourneykit.modules.sport.dto.SportCatalogDtos.DefaultEventTemplateDto;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.entity.SportFieldTemplate;
import com.tourneykit.modules.sport.repository.SportFieldTemplateRepository;
import com.tourneykit.modules.sport.service.SportCatalogService;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Clones sport default events and field templates into tournament-scoped tables.
 * Guaranteed idempotent: never mutates master templates, never duplicates existing
 * keys, and never overwrites organizer-customized fields or events.
 */
@Service
@RequiredArgsConstructor
public class TournamentConfigCloneService {

    private final TournamentRepository tournamentRepository;
    private final SportCatalogService sportCatalogService;
    private final SportFieldTemplateRepository sportFieldTemplateRepository;
    private final TournamentEventRepository tournamentEventRepository;
    private final TournamentRegistrationFieldRepository fieldRepository;

    public record CloneSummary(int clonedEvents, int skippedEvents, int clonedFields, int skippedFields) {}

    @Transactional
    public CloneSummary cloneFromSport(Tournament tournament, Sport sport, boolean cloneDefaultEvents) {
        List<ParticipationType> supportedTypes = sportCatalogService.parseParticipationTypes(sport);

        int clonedEvents = 0;
        int skippedEvents = 0;
        if (cloneDefaultEvents) {
            List<DefaultEventTemplateDto> defaultEvents = sportCatalogService.parseDefaultEvents(sport);
            int order = 1;
            for (DefaultEventTemplateDto ev : defaultEvents) {
                if (ev.participationType() == null || !supportedTypes.contains(ev.participationType())) {
                    continue;
                }
                if (tournamentEventRepository.existsByTournamentIdAndEventCodeIgnoreCase(
                        tournament.getId(), ev.eventCode())) {
                    skippedEvents++;
                    continue;
                }
                tournamentEventRepository.save(TournamentEvent.builder()
                        .tournamentId(tournament.getId())
                        .eventCode(ev.eventCode().trim().toUpperCase())
                        .name(ev.name().trim())
                        .participationType(ev.participationType())
                        .genderRule(ev.genderRule() != null ? ev.genderRule() : GenderRule.ANY)
                        .minParticipants(Math.max(1, ev.minParticipants()))
                        .maxParticipants(Math.max(Math.max(1, ev.minParticipants()), ev.maxParticipants()))
                        .displayOrder(order++)
                        .active(true)
                        .build());
                clonedEvents++;
            }
        }

        List<SportFieldTemplate> templates = sportFieldTemplateRepository
                .findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(sport.getId());

        int clonedFields = 0;
        int skippedFields = 0;
        for (SportFieldTemplate tpl : templates) {
            if (fieldRepository.existsByTournamentIdAndScopeAndFieldKeyIgnoreCase(
                    tournament.getId(), tpl.getScope(), tpl.getFieldKey())) {
                skippedFields++;
                continue;
            }
            fieldRepository.save(TournamentRegistrationField.builder()
                    .tournamentId(tournament.getId())
                    .sourceTemplateId(tpl.getId())
                    .scope(tpl.getScope())
                    .fieldKey(tpl.getFieldKey())
                    .label(tpl.getLabel())
                    .dataType(tpl.getDataType())
                    .required(tpl.isRequired())
                    .enabled(true)
                    .systemLocked(false)
                    .uniqueScope(tpl.getUniqueScope())
                    .optionsJson(tpl.getOptionsJson())
                    .validationRulesJson(tpl.getValidationRulesJson())
                    .displayOrder(tpl.getDisplayOrder())
                    .archived(false)
                    .build());
            clonedFields++;
        }

        return new CloneSummary(clonedEvents, skippedEvents, clonedFields, skippedFields);
    }

    /**
     * Event-aware auto-clone: validates the target event belongs to the tournament
     * and its participationType is supported by the tournament's sport, then clones
     * missing field templates relevant to that event's participation type without
     * overwriting organizer edits.
     */
    @Transactional
    public CloneSummary cloneForEvent(Long tournamentId, Long eventId) {
        Tournament tournament = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));
        if (tournament.getSportId() == null) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Giải đấu chưa được gắn môn thể thao chuẩn");
        }
        Sport sport = sportCatalogService.requireActiveSport(tournament.getSportId());
        TournamentEvent event = tournamentEventRepository.findByIdAndTournamentId(eventId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy nội dung thi đấu trong giải"));

        List<ParticipationType> supportedTypes = sportCatalogService.parseParticipationTypes(sport);
        if (!supportedTypes.contains(event.getParticipationType())) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Hình thức tham gia " + event.getParticipationType() + " không được hỗ trợ bởi môn " + sport.getName());
        }

        List<SportFieldTemplate> templates = sportFieldTemplateRepository
                .findBySportIdAndActiveTrueOrderByScopeAscDisplayOrderAscIdAsc(sport.getId());

        int clonedFields = 0;
        int skippedFields = 0;
        for (SportFieldTemplate tpl : templates) {
            if (event.getParticipationType() != ParticipationType.TEAM && tpl.getScope() == FieldScope.TEAM) {
                continue;
            }
            if (fieldRepository.existsByTournamentIdAndScopeAndFieldKeyIgnoreCase(
                    tournamentId, tpl.getScope(), tpl.getFieldKey())) {
                skippedFields++;
                continue;
            }
            fieldRepository.save(TournamentRegistrationField.builder()
                    .tournamentId(tournamentId)
                    .sourceTemplateId(tpl.getId())
                    .scope(tpl.getScope())
                    .fieldKey(tpl.getFieldKey())
                    .label(tpl.getLabel())
                    .dataType(tpl.getDataType())
                    .required(tpl.isRequired())
                    .enabled(true)
                    .systemLocked(false)
                    .uniqueScope(tpl.getUniqueScope())
                    .optionsJson(tpl.getOptionsJson())
                    .validationRulesJson(tpl.getValidationRulesJson())
                    .displayOrder(tpl.getDisplayOrder())
                    .archived(false)
                    .build());
            clonedFields++;
        }

        return new CloneSummary(0, 0, clonedFields, skippedFields);
    }
}
