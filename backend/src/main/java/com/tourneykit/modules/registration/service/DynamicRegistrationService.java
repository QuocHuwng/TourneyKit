package com.tourneykit.modules.registration.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment.RoleType;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.TournamentRoleRepository;
import com.tourneykit.modules.player.entity.TeamMember;
import com.tourneykit.modules.player.repository.TeamMemberRepository;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.AthleteInput;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.EntrySubmissionInput;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.MemberInput;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.ParticipantResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.PublicEventOption;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.PublicRegistrationSchemaResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.RegistrationDetailResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.RegistrationEntryDetailResponse;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.ReviewEntryRequest;
import com.tourneykit.modules.registration.dto.DynamicRegistrationDtos.SubmitRegistrationRequest;
import com.tourneykit.modules.registration.dto.TournamentRegConfigDtos.TournamentFieldResponse;
import com.tourneykit.modules.registration.entity.ParticipantRole;
import com.tourneykit.modules.registration.entity.Registration;
import com.tourneykit.modules.registration.entity.RegistrationEntry;
import com.tourneykit.modules.registration.entity.RegistrationEntryParticipant;
import com.tourneykit.modules.registration.entity.RegistrationEntryStatus;
import com.tourneykit.modules.registration.entity.RegistrationStatus;
import com.tourneykit.modules.registration.entity.RegistrationUniqueClaim;
import com.tourneykit.modules.registration.entity.TournamentAthlete;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.registration.entity.TournamentRegistrationField;
import com.tourneykit.modules.registration.repository.RegistrationEntryParticipantRepository;
import com.tourneykit.modules.registration.repository.RegistrationEntryRepository;
import com.tourneykit.modules.registration.repository.RegistrationRepository;
import com.tourneykit.modules.registration.repository.RegistrationUniqueClaimRepository;
import com.tourneykit.modules.registration.repository.TournamentAthleteRepository;
import com.tourneykit.modules.registration.repository.TournamentEventRepository;
import com.tourneykit.modules.registration.repository.TournamentRegistrationFieldRepository;
import com.tourneykit.modules.registration.validator.AthleteIdentityResolver;
import com.tourneykit.modules.registration.validator.AthleteIdentityResolver.ResolvedIdentity;
import com.tourneykit.modules.registration.validator.DynamicFieldValidator;
import com.tourneykit.modules.registration.validator.RegistrationStatusCalculator;
import com.tourneykit.modules.sport.entity.FieldScope;
import com.tourneykit.modules.sport.entity.GenderRule;
import com.tourneykit.modules.sport.entity.ParticipationType;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.entity.UniqueScope;
import com.tourneykit.modules.sport.service.SportCatalogService;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DynamicRegistrationService {

    private static final List<RegistrationEntryStatus> ACTIVE_ENTRY_STATUSES =
            List.of(RegistrationEntryStatus.PENDING, RegistrationEntryStatus.APPROVED);

    private final TournamentRepository tournamentRepository;
    private final TournamentEventRepository eventRepository;
    private final TournamentRegistrationFieldRepository fieldRepository;
    private final TournamentAthleteRepository athleteRepository;
    private final RegistrationRepository registrationRepository;
    private final RegistrationEntryRepository entryRepository;
    private final RegistrationEntryParticipantRepository participantRepository;
    private final RegistrationUniqueClaimRepository uniqueClaimRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final TournamentRoleRepository tournamentRoleRepository;
    private final SportCatalogService sportCatalogService;
    private final AthleteIdentityResolver identityResolver;
    private final DynamicFieldValidator fieldValidator;
    private final TournamentAccessGuard accessGuard;
    private final AuditService auditService;

    // -------------------------------------------------------------------------
    // 1. PUBLIC REGISTRATION SCHEMA (No sensitive athlete data)
    // -------------------------------------------------------------------------
    public PublicRegistrationSchemaResponse getPublicRegistrationSchema(String inviteCode) {
        Tournament tournament = tournamentRepository.findByInviteCodeIgnoreCase(inviteCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Mã mời giải đấu không hợp lệ"));

        Sport sport = tournament.getSportId() != null
                ? sportCatalogService.requireActiveSport(tournament.getSportId())
                : null;

        boolean open = isRegistrationOpen(tournament);

        List<PublicEventOption> events = eventRepository
                .findByTournamentIdAndActiveTrueOrderByDisplayOrderAscIdAsc(tournament.getId())
                .stream()
                .map(ev -> {
                    long activeCount = entryRepository.countByTournamentIdAndEventIdAndStatusIn(
                            tournament.getId(), ev.getId(), ACTIVE_ENTRY_STATUSES);
                    Integer remaining = ev.getMaxEntries() != null
                            ? Math.max(0, ev.getMaxEntries() - (int) activeCount)
                            : null;
                    return new PublicEventOption(
                            ev.getId(),
                            ev.getEventCode(),
                            ev.getName(),
                            ev.getParticipationType(),
                            ev.getGenderRule(),
                            ev.getMinParticipants(),
                            ev.getMaxParticipants(),
                            ev.getMaxEntries(),
                            activeCount,
                            remaining
                    );
                })
                .toList();

        List<TournamentFieldResponse> fields = fieldRepository
                .findByTournamentIdAndArchivedFalseAndEnabledTrueOrderByScopeAscDisplayOrderAscIdAsc(tournament.getId())
                .stream()
                .map(f -> new TournamentFieldResponse(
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
                ))
                .toList();

        return new PublicRegistrationSchemaResponse(
                tournament.getId(),
                tournament.getCode(),
                tournament.getInviteCode(),
                tournament.getTitle(),
                tournament.getStatus(),
                open,
                tournament.getSportId(),
                sport != null ? sport.getCode() : null,
                sport != null ? sport.getName() : tournament.getSport(),
                sport != null && sport.isUsesJerseyNumber(),
                sport != null ? sport.getJerseyMin() : null,
                sport != null ? sport.getJerseyMax() : null,
                tournament.isAllowMultiEventRegistration(),
                tournament.getMaxEventsPerAthlete(),
                events,
                fields
        );
    }

    // -------------------------------------------------------------------------
    // 2. ATOMIC MULTI-EVENT / INDIVIDUAL / PAIR / TEAM SUBMISSION
    // -------------------------------------------------------------------------
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public RegistrationDetailResponse submitRegistration(
            String inviteCode, SubmitRegistrationRequest req, String userEmail) {
        User submitter = accessGuard.requireUser(userEmail);
        Tournament tournament = tournamentRepository.findByInviteCodeIgnoreCase(inviteCode.trim())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Mã mời giải đấu không hợp lệ"));

        if (!isRegistrationOpen(tournament)) {
            throw new AppException(ErrorCode.CONFLICT, "Giải đấu hiện không mở đăng ký");
        }

        // Idempotency guard: return existing submission cleanly without creating duplicates
        String idempotencyKey = (req.idempotencyKey() != null && !req.idempotencyKey().isBlank())
                ? req.idempotencyKey().trim()
                : null;
        if (idempotencyKey != null) {
            Optional<Registration> existing = registrationRepository
                    .findByTournamentIdAndIdempotencyKey(tournament.getId(), idempotencyKey);
            if (existing.isPresent()) {
                Registration reg = existing.get();
                if (reg.getSubmittedByUserId() != null && !Objects.equals(reg.getSubmittedByUserId(), submitter.getId())) {
                    throw new AppException(ErrorCode.CONFLICT, "Mã idempotencyKey đã được sử dụng bởi tài khoản khác");
                }
                return buildRegistrationDetail(reg);
            }
        }

        if (req.entries().size() > 1 && !tournament.isAllowMultiEventRegistration()) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Giải đấu này không cho phép đăng ký nhiều nội dung trong cùng một lần gửi");
        }

        // Prevent duplicate eventIds in the same submission
        List<Long> requestedEventIds = req.entries().stream().map(EntrySubmissionInput::eventId).toList();
        if (new HashSet<>(requestedEventIds).size() != requestedEventIds.size()) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Không được chọn trùng nội dung thi đấu trong cùng một lần đăng ký");
        }

        // Deadlock-free PESSIMISTIC_WRITE lock ordered by eventId ASC
        List<Long> sortedEventIds = requestedEventIds.stream().sorted().toList();
        List<TournamentEvent> lockedEvents = eventRepository
                .findAllByTournamentIdAndIdInForUpdate(tournament.getId(), sortedEventIds);
        if (lockedEvents.size() != sortedEventIds.size()) {
            throw new AppException(ErrorCode.NOT_FOUND, "Một hoặc nhiều nội dung thi đấu không thuộc giải đấu này");
        }
        Map<Long, TournamentEvent> eventMap = lockedEvents.stream()
                .collect(Collectors.toMap(TournamentEvent::getId, e -> e));

        Sport sport = tournament.getSportId() != null
                ? sportCatalogService.requireActiveSport(tournament.getSportId())
                : null;
        List<ParticipationType> supportedTypes = sport != null
                ? sportCatalogService.parseParticipationTypes(sport)
                : List.of(ParticipationType.INDIVIDUAL, ParticipationType.PAIR, ParticipationType.TEAM);

        Map<FieldScope, List<TournamentRegistrationField>> fieldsByScope = groupActiveFields(tournament.getId());

        // Validate contact phone format if provided
        String normalizedContactPhone = identityResolver.normalizePhone(req.contact().phone());

        Registration registration = registrationRepository.save(Registration.builder()
                .tournamentId(tournament.getId())
                .submittedByUserId(submitter.getId())
                .contactName(req.contact().name().trim())
                .contactEmail(req.contact().email().trim().toLowerCase())
                .contactPhone(normalizedContactPhone)
                .status(RegistrationStatus.PENDING)
                .idempotencyKey(idempotencyKey)
                .build());

        Map<String, TournamentAthlete> athleteCache = new HashMap<>();
        Map<Long, Integer> newEventsPerAthlete = new HashMap<>();

        for (EntrySubmissionInput entryInput : req.entries()) {
            TournamentEvent event = eventMap.get(entryInput.eventId());
            if (!event.isActive()) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Nội dung '" + event.getName() + "' hiện đã đóng đăng ký");
            }
            if (!supportedTypes.contains(event.getParticipationType())) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Hình thức tham gia " + event.getParticipationType() + " không hợp lệ với môn thể thao");
            }

            // Capacity check under PESSIMISTIC_WRITE lock
            if (event.getMaxEntries() != null) {
                long currentActive = entryRepository.countByTournamentIdAndEventIdAndStatusIn(
                        tournament.getId(), event.getId(), ACTIVE_ENTRY_STATUSES);
                if (currentActive >= event.getMaxEntries()) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Nội dung '" + event.getName() + "' đã đủ số lượng đăng ký tối đa (" + event.getMaxEntries() + ")");
                }
            }

            Map<String, Object> sanitizedEntryAttrs = fieldValidator.validateAndSanitize(
                    fieldsByScope.getOrDefault(FieldScope.ENTRY, List.of()),
                    entryInput.entryAttributes(),
                    "Nội dung " + event.getName());

            List<PreparedParticipant> preparedParticipants = prepareParticipants(
                    tournament, sport, event, req, entryInput, submitter, fieldsByScope);

            // Validate GenderRule & DateOfBirth
            validateGenderRule(event, preparedParticipants);

            // Validate Team & build competitor if TEAM event
            Team createdTeam = null;
            String entryName;
            Map<String, Object> sanitizedTeamAttrs = Map.of();

            if (event.getParticipationType() == ParticipationType.TEAM) {
                if (entryInput.team() == null || entryInput.team().name() == null || entryInput.team().name().isBlank()) {
                    throw new AppException(ErrorCode.BAD_REQUEST, "Đăng ký đội bắt buộc phải có tên đội");
                }
                entryName = entryInput.team().name().trim();
                sanitizedTeamAttrs = fieldValidator.validateAndSanitize(
                        fieldsByScope.getOrDefault(FieldScope.TEAM, List.of()),
                        entryInput.team().attributes(),
                        "Đội " + entryName);

                // Check team name uniqueness within the event
                String normalizedTeamName = entryName.toLowerCase();
                if (uniqueClaimRepository.existsByTournamentIdAndUniqueScopeAndScopeRefIdAndFieldKeyAndNormalizedValueAndActiveGuard(
                        tournament.getId(), UniqueScope.EVENT, event.getId(), "team_name", normalizedTeamName,
                        RegistrationUniqueClaim.ACTIVE_GUARD_VALUE)) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Tên đội '" + entryName + "' đã tồn tại trong nội dung " + event.getName());
                }

                createdTeam = teamRepository.save(Team.builder()
                        .tournamentId(tournament.getId())
                        .eventId(event.getId())
                        .entryType(ParticipationType.TEAM)
                        .name(entryName)
                        .captainUserId(submitter.getId())
                        .captainName(req.contact().name().trim())
                        .captainEmail(req.contact().email().trim().toLowerCase())
                        .registrationStatus("PENDING")
                        .attributesJson(sanitizedTeamAttrs.isEmpty() ? null : sportCatalogService.writeJson(sanitizedTeamAttrs))
                        .build());

                // Sync TeamMember rows for legacy UI compatibility
                for (PreparedParticipant pp : preparedParticipants) {
                    teamMemberRepository.save(TeamMember.builder()
                            .teamId(createdTeam.getId())
                            .fullName(pp.fullName)
                            .jerseyNumber(pp.jerseyNumber != null ? String.valueOf(pp.jerseyNumber) : null)
                            .position(pp.participantAttrs.get("position") != null
                                    ? String.valueOf(pp.participantAttrs.get("position"))
                                    : null)
                            .captain(pp.role == ParticipantRole.CAPTAIN)
                            .build());
                }
            } else if (event.getParticipationType() == ParticipationType.PAIR) {
                entryName = preparedParticipants.get(0).fullName + " / " + preparedParticipants.get(1).fullName;
            } else {
                entryName = preparedParticipants.get(0).fullName;
            }

            RegistrationEntry entry = entryRepository.save(RegistrationEntry.builder()
                    .registrationId(registration.getId())
                    .registration(registration)
                    .tournamentId(tournament.getId())
                    .eventId(event.getId())
                    .event(event)
                    .teamId(createdTeam != null ? createdTeam.getId() : null)
                    .team(createdTeam)
                    .entryName(entryName)
                    .status(RegistrationEntryStatus.PENDING)
                    .attributesJson(sanitizedEntryAttrs.isEmpty() ? null : sportCatalogService.writeJson(sanitizedEntryAttrs))
                    .build());

            // Register team_name unique claim for TEAM event
            if (createdTeam != null) {
                saveUniqueClaim(tournament.getId(), entry.getId(), null, UniqueScope.EVENT, event.getId(),
                        "team_name", entryName.toLowerCase(), "Tên đội '" + entryName + "'");
            }

            // Register ENTRY & TEAM custom unique claims
            saveFieldUniqueClaims(tournament.getId(), event.getId(), entry.getId(), null,
                    fieldsByScope.getOrDefault(FieldScope.ENTRY, List.of()), sanitizedEntryAttrs);
            if (createdTeam != null) {
                saveFieldUniqueClaims(tournament.getId(), event.getId(), entry.getId(), null,
                        fieldsByScope.getOrDefault(FieldScope.TEAM, List.of()), sanitizedTeamAttrs);
            }

            // Persist athletes, participants, snapshots & participant/profile unique claims
            Set<Long> seenAthletesInEntry = new HashSet<>();
            Set<Integer> seenJerseysInEntry = new HashSet<>();

            for (PreparedParticipant pp : preparedParticipants) {
                TournamentAthlete athlete = upsertTournamentAthlete(tournament.getId(), pp, athleteCache);

                if (!seenAthletesInEntry.add(athlete.getId())) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            "Vận động viên '" + pp.fullName + "' bị trùng lặp trong cùng một nội dung đăng ký");
                }

                // Multi-event cap per athlete
                long existingActiveCount = participantRepository.countByTournamentIdAndAthleteIdAndActiveGuard(
                        tournament.getId(), athlete.getId(), RegistrationEntryParticipant.ACTIVE_GUARD_VALUE);
                int addedInThisTx = newEventsPerAthlete.merge(athlete.getId(), 1, Integer::sum);
                if (existingActiveCount + addedInThisTx > tournament.getMaxEventsPerAthlete()) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Vận động viên '" + pp.fullName + "' vượt quá giới hạn tối đa "
                                    + tournament.getMaxEventsPerAthlete() + " nội dung trong giải đấu");
                }

                // Anti-duplicate athlete in same event (Service check + DB uk_rep_active_athlete_event)
                if (participantRepository.existsByTournamentIdAndEventIdAndAthleteIdAndActiveGuard(
                        tournament.getId(), event.getId(), athlete.getId(),
                        RegistrationEntryParticipant.ACTIVE_GUARD_VALUE)) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Vận động viên '" + pp.fullName + "' đã đăng ký nội dung '" + event.getName() + "'");
                }

                // Jersey number uniqueness within team
                if (pp.jerseyNumber != null && !seenJerseysInEntry.add(pp.jerseyNumber)) {
                    throw new AppException(ErrorCode.CONFLICT,
                            "Số áo " + pp.jerseyNumber + " bị trùng trong đội '" + entryName + "'");
                }

                String snapshotJson = buildAthleteSnapshotJson(athlete, pp);

                participantRepository.save(RegistrationEntryParticipant.builder()
                        .entryId(entry.getId())
                        .entry(entry)
                        .tournamentId(tournament.getId())
                        .eventId(event.getId())
                        .athleteId(athlete.getId())
                        .athlete(athlete)
                        .role(pp.role)
                        .jerseyNumber(pp.jerseyNumber)
                        .participantAttributesJson(pp.participantAttrs.isEmpty()
                                ? null
                                : sportCatalogService.writeJson(pp.participantAttrs))
                        .athleteSnapshotJson(snapshotJson)
                        .activeGuard(RegistrationEntryParticipant.ACTIVE_GUARD_VALUE)
                        .build());

                saveFieldUniqueClaims(tournament.getId(), event.getId(), entry.getId(), athlete.getId(),
                        fieldsByScope.getOrDefault(FieldScope.ATHLETE_PROFILE, List.of()), pp.profileAttrs);
                saveFieldUniqueClaims(tournament.getId(), event.getId(), entry.getId(), athlete.getId(),
                        fieldsByScope.getOrDefault(FieldScope.PARTICIPANT, List.of()), pp.participantAttrs);
            }
        }

        // Assign CAPTAIN role if submitter has no role in tournament yet
        if (tournamentRoleRepository.findByTournamentIdAndUserId(tournament.getId(), submitter.getId()).isEmpty()) {
            tournamentRoleRepository.save(TournamentRoleAssignment.builder()
                    .tournamentId(tournament.getId())
                    .userId(submitter.getId())
                    .role(RoleType.CAPTAIN)
                    .build());
        }

        // Flush inside transaction so any Layer 3 DB unique constraint fires cleanly before commit
        participantRepository.flush();
        uniqueClaimRepository.flush();

        auditService.record(tournament.getId(), submitter,
                "Gửi hồ sơ đăng ký (" + req.entries().size() + " nội dung)",
                "REGISTRATION", String.valueOf(registration.getId()), "INFO");

        return buildRegistrationDetail(registration);
    }

    // -------------------------------------------------------------------------
    // 3. REVIEW & CENTRALIZED STATE TRANSITION ENGINE
    // -------------------------------------------------------------------------
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public RegistrationEntryDetailResponse reviewEntry(
            Long tournamentId, Long entryId, ReviewEntryRequest req, String userEmail) {
        User reviewer = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        if (req.targetStatus() == RegistrationEntryStatus.PENDING) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Không hỗ trợ chuyển trạng thái về PENDING qua API xét duyệt");
        }
        return transitionEntryStatus(tournamentId, entryId, req.targetStatus(), reviewer, req.reviewNote());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public RegistrationEntryDetailResponse withdrawMyEntry(
            Long registrationId, Long entryId, String userEmail) {
        User user = accessGuard.requireUser(userEmail);
        Registration reg = registrationRepository.findById(registrationId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ đăng ký"));
        if (!Objects.equals(reg.getSubmittedByUserId(), user.getId())) {
            throw new AppException(ErrorCode.FORBIDDEN, "Bạn không có quyền rút hồ sơ đăng ký của người khác");
        }
        RegistrationEntry entry = entryRepository.findByIdAndTournamentId(entryId, reg.getTournamentId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy nội dung đăng ký"));
        if (!Objects.equals(entry.getRegistrationId(), reg.getId())) {
            throw new AppException(ErrorCode.NOT_FOUND, "Nội dung không thuộc hồ sơ đăng ký này");
        }
        if (entry.getStatus() == RegistrationEntryStatus.APPROVED) {
            throw new AppException(ErrorCode.CONFLICT, "Hồ sơ đã được duyệt, vui lòng liên hệ Ban tổ chức để rút lui");
        }
        return transitionEntryStatus(reg.getTournamentId(), entryId, RegistrationEntryStatus.WITHDRAWN,
                user, "Người đăng ký tự rút hồ sơ");
    }

    /**
     * Single centralized state-transition mechanism that atomically synchronizes:
     * 1. RegistrationEntry.status
     * 2. RegistrationEntryParticipant.active_guard (and snapshot_locked_at on APPROVED)
     * 3. RegistrationUniqueClaim.active_guard
     * 4. Team competitor lifecycle (create on APPROVED for INDIVIDUAL/PAIR; sync status)
     * 5. Parent Registration.status derived via RegistrationStatusCalculator
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public RegistrationEntryDetailResponse transitionEntryStatus(
            Long tournamentId,
            Long entryId,
            RegistrationEntryStatus targetStatus,
            User actor,
            String note) {

        RegistrationEntry entry = entryRepository.findByIdAndTournamentId(entryId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy nội dung đăng ký"));

        Registration registration = registrationRepository.findByIdAndTournamentId(entry.getRegistrationId(), tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ đăng ký gốc"));

        if (entry.getStatus() == targetStatus) {
            return buildEntryDetail(entry, requireEvent(entry.getEventId(), tournamentId));
        }

        // Lock event when activating / approving to enforce maxEntries safely
        TournamentEvent event = eventRepository
                .findAllByTournamentIdAndIdInForUpdate(tournamentId, List.of(entry.getEventId()))
                .stream().findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy nội dung thi đấu"));

        boolean wasActive = ACTIVE_ENTRY_STATUSES.contains(entry.getStatus());
        boolean willBeActive = ACTIVE_ENTRY_STATUSES.contains(targetStatus);

        if (!wasActive && willBeActive && event.getMaxEntries() != null) {
            long currentActive = entryRepository.countByTournamentIdAndEventIdAndStatusIn(
                    tournamentId, event.getId(), ACTIVE_ENTRY_STATUSES);
            if (currentActive >= event.getMaxEntries()) {
                throw new AppException(ErrorCode.CONFLICT,
                        "Nội dung '" + event.getName() + "' đã đủ số suất tối đa, không thể duyệt lại");
            }
        }

        Byte guardValue = willBeActive ? RegistrationEntryParticipant.ACTIVE_GUARD_VALUE : null;
        Instant now = Instant.now();

        entry.setStatus(targetStatus);
        entry.setReviewNote(note != null ? note.trim() : null);
        entry.setReviewedBy(actor.getId());
        entry.setReviewedAt(now);

        // Synchronize active_guard on participants and unique claims (DB re-enforces uniqueness on re-approve!)
        participantRepository.updateActiveGuardByEntryId(entry.getId(), guardValue);
        uniqueClaimRepository.updateActiveGuardByEntryId(entry.getId(), guardValue);

        // Lock athlete snapshot and synchronize Team competitor lifecycle
        if (targetStatus == RegistrationEntryStatus.APPROVED) {
            List<RegistrationEntryParticipant> participants = participantRepository.findByEntryIdOrderByIdAsc(entry.getId());
            for (RegistrationEntryParticipant p : participants) {
                if (p.getSnapshotLockedAt() == null) {
                    p.setSnapshotLockedAt(now);
                    participantRepository.save(p);
                }
            }
            if (entry.getTeamId() != null) {
                Team team = teamRepository.findById(entry.getTeamId())
                        .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy competitor liên kết"));
                team.setRegistrationStatus("APPROVED");
                teamRepository.save(team);
            } else {
                // Dedicated competitor in teams for INDIVIDUAL / PAIR upon APPROVED
                Team competitor = teamRepository.save(Team.builder()
                        .tournamentId(tournamentId)
                        .eventId(event.getId())
                        .entryType(event.getParticipationType())
                        .name(entry.getEntryName())
                        .captainUserId(registration.getSubmittedByUserId())
                        .captainName(registration.getContactName())
                        .captainEmail(registration.getContactEmail())
                        .registrationStatus("APPROVED")
                        .build());
                entry.setTeamId(competitor.getId());
            }
        } else if (targetStatus == RegistrationEntryStatus.REJECTED || targetStatus == RegistrationEntryStatus.WITHDRAWN) {
            if (entry.getTeamId() != null) {
                teamRepository.findById(entry.getTeamId()).ifPresent(team -> {
                    team.setRegistrationStatus(targetStatus.name());
                    teamRepository.save(team);
                });
            }
        }

        entryRepository.saveAndFlush(entry);

        // Derive parent Registration.status strictly from all sibling entries
        List<RegistrationEntryStatus> siblingStatuses = entryRepository
                .findByRegistrationIdOrderByIdAsc(registration.getId())
                .stream()
                .map(RegistrationEntry::getStatus)
                .toList();
        RegistrationStatus derivedStatus = RegistrationStatusCalculator.calculate(siblingStatuses);
        registration.setStatus(derivedStatus);
        registrationRepository.save(registration);

        auditService.record(tournamentId, actor,
                "Chuyển trạng thái nội dung '" + entry.getEntryName() + "' -> " + targetStatus,
                "REGISTRATION_ENTRY", String.valueOf(entry.getId()), "INFO");

        return buildEntryDetail(entry, event);
    }

    // -------------------------------------------------------------------------
    // 4. QUERY APIs (Organizer/Admin Review + Submitter Self-View)
    // -------------------------------------------------------------------------
    public List<RegistrationEntryDetailResponse> listEntriesForOrganizer(
            Long tournamentId,
            Long eventId,
            RegistrationEntryStatus status,
            Instant from,
            Instant to,
            String userEmail) {
        accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);

        List<RegistrationEntry> entries = eventId != null
                ? entryRepository.findAllWithEventAndRegistrationByTournamentIdAndEventId(tournamentId, eventId)
                : entryRepository.findAllWithEventAndRegistrationByTournamentId(tournamentId);

        List<RegistrationEntry> filtered = entries.stream()
                .filter(e -> status == null || e.getStatus() == status)
                .filter(e -> from == null || !e.getCreatedAt().isBefore(from))
                .filter(e -> to == null || !e.getCreatedAt().isAfter(to))
                .toList();

        if (filtered.isEmpty()) {
            return List.of();
        }

        List<Long> entryIds = filtered.stream().map(RegistrationEntry::getId).toList();
        Map<Long, List<RegistrationEntryParticipant>> participantsByEntry = participantRepository
                .findAllWithAthleteByEntryIdIn(entryIds)
                .stream()
                .collect(Collectors.groupingBy(RegistrationEntryParticipant::getEntryId));

        return filtered.stream()
                .map(e -> toEntryResponse(e, e.getEvent(), participantsByEntry.getOrDefault(e.getId(), List.of())))
                .toList();
    }

    public RegistrationDetailResponse getRegistrationDetail(
            Long tournamentId, Long registrationId, String userEmail) {
        User caller = accessGuard.requireUser(userEmail);
        Registration reg = registrationRepository.findByIdAndTournamentId(registrationId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy hồ sơ đăng ký"));

        boolean isSubmitter = Objects.equals(reg.getSubmittedByUserId(), caller.getId());
        if (!isSubmitter) {
            accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        }
        return buildRegistrationDetail(reg);
    }

    public List<RegistrationDetailResponse> listMyRegistrations(String userEmail) {
        User user = accessGuard.requireUser(userEmail);
        List<Registration> regs = registrationRepository.findBySubmittedByUserIdOrderByCreatedAtDesc(user.getId());
        if (regs.isEmpty()) {
            return List.of();
        }

        List<Long> regIds = regs.stream().map(Registration::getId).toList();
        List<RegistrationEntry> allEntries = entryRepository.findAllWithEventByRegistrationIdIn(regIds);
        List<Long> entryIds = allEntries.stream().map(RegistrationEntry::getId).toList();

        Map<Long, List<RegistrationEntryParticipant>> participantsByEntry = entryIds.isEmpty()
                ? Map.of()
                : participantRepository.findAllWithAthleteByEntryIdIn(entryIds)
                        .stream()
                        .collect(Collectors.groupingBy(RegistrationEntryParticipant::getEntryId));

        Map<Long, List<RegistrationEntry>> entriesByReg = allEntries.stream()
                .collect(Collectors.groupingBy(RegistrationEntry::getRegistrationId));

        return regs.stream()
                .map(reg -> {
                    List<RegistrationEntryDetailResponse> entryDtos = entriesByReg
                            .getOrDefault(reg.getId(), List.of())
                            .stream()
                            .map(e -> toEntryResponse(e, e.getEvent(),
                                    participantsByEntry.getOrDefault(e.getId(), List.of())))
                            .toList();
                    return toRegistrationResponse(reg, entryDtos);
                })
                .toList();
    }

    // -------------------------------------------------------------------------
    // INTERNAL HELPERS
    // -------------------------------------------------------------------------
    private record PreparedParticipant(
            String fullName,
            ResolvedIdentity identity,
            Long linkedUserId,
            String gender,
            LocalDate dateOfBirth,
            ParticipantRole role,
            Integer jerseyNumber,
            Map<String, Object> profileAttrs,
            Map<String, Object> participantAttrs
    ) {}

    private List<PreparedParticipant> prepareParticipants(
            Tournament tournament,
            Sport sport,
            TournamentEvent event,
            SubmitRegistrationRequest req,
            EntrySubmissionInput entryInput,
            User submitter,
            Map<FieldScope, List<TournamentRegistrationField>> fieldsByScope) {

        List<TournamentRegistrationField> profileFields =
                fieldsByScope.getOrDefault(FieldScope.ATHLETE_PROFILE, List.of());
        List<TournamentRegistrationField> participantFields =
                fieldsByScope.getOrDefault(FieldScope.PARTICIPANT, List.of());

        boolean usesJersey = sport != null && sport.isUsesJerseyNumber()
                && event.getParticipationType() == ParticipationType.TEAM;
        boolean requireContact = tournament.isAllowMultiEventRegistration()
                || event.getParticipationType() == ParticipationType.INDIVIDUAL
                || event.getParticipationType() == ParticipationType.PAIR;

        List<PreparedParticipant> result = new ArrayList<>();

        if (event.getParticipationType() == ParticipationType.INDIVIDUAL) {
            if (req.primaryAthlete() == null) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Đăng ký cá nhân bắt buộc phải có thông tin vận động viên chính");
            }
            result.add(prepareSingleAthlete(
                    req.primaryAthlete(), ParticipantRole.PLAYER, submitter.getId(),
                    null, entryInput.participantAttributes(),
                    profileFields, participantFields, requireContact, false, sport, usesJersey));

        } else if (event.getParticipationType() == ParticipationType.PAIR) {
            if (req.primaryAthlete() == null || entryInput.partner() == null) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Nội dung đôi '" + event.getName() + "' bắt buộc phải có thông tin VĐV chính và đồng đội");
            }
            PreparedParticipant p1 = prepareSingleAthlete(
                    req.primaryAthlete(), ParticipantRole.PLAYER, submitter.getId(),
                    null, entryInput.participantAttributes(),
                    profileFields, participantFields, true, false, sport, false);
            PreparedParticipant p2 = prepareSingleAthlete(
                    entryInput.partner(), ParticipantRole.PARTNER, null,
                    null, entryInput.partnerParticipantAttributes(),
                    profileFields, participantFields, true, false, sport, false);
            if (p1.identity.normalizedIdentity().equals(p2.identity.normalizedIdentity())) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Không thể tự ghép cặp với chính mình trong nội dung đôi");
            }
            result.add(p1);
            result.add(p2);

        } else {
            // TEAM
            List<MemberInput> members = entryInput.members();
            if (members == null || members.size() < event.getMinParticipants() || members.size() > event.getMaxParticipants()) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Số lượng thành viên của đội phải từ " + event.getMinParticipants()
                                + " đến " + event.getMaxParticipants() + " người");
            }
            for (int i = 0; i < members.size(); i++) {
                MemberInput m = members.get(i);
                validateDateOfBirth(m.dateOfBirth(), m.fullName());
                ParticipantRole role = m.role() != null ? m.role() : (i == 0 ? ParticipantRole.CAPTAIN : ParticipantRole.PLAYER);
                Long linkedUserId = (role == ParticipantRole.CAPTAIN
                        && m.email() != null && m.email().trim().equalsIgnoreCase(submitter.getEmail()))
                        ? submitter.getId()
                        : null;

                ResolvedIdentity identity = identityResolver.resolve(
                        m.email(), m.phone(), linkedUserId,
                        tournament.isAllowMultiEventRegistration(),
                        !tournament.isAllowMultiEventRegistration());

                Map<String, Object> rawParticipantAttrs = m.participantAttributes() != null
                        ? new LinkedHashMap<>(m.participantAttributes())
                        : new LinkedHashMap<>();
                Integer jersey = resolveAndValidateJersey(m.jerseyNumber(), rawParticipantAttrs, sport, usesJersey, m.fullName());
                if (usesJersey && jersey != null) {
                    rawParticipantAttrs.put("jersey_number", jersey);
                }

                Map<String, Object> sanitizedProfile = fieldValidator.validateAndSanitize(
                        profileFields, m.profileAttributes(), "Hồ sơ " + m.fullName());
                Map<String, Object> sanitizedPart = fieldValidator.validateAndSanitize(
                        participantFields, rawParticipantAttrs, "Thành viên " + m.fullName());

                result.add(new PreparedParticipant(
                        m.fullName().trim(),
                        identity,
                        linkedUserId,
                        normalizeGender(m.gender()),
                        m.dateOfBirth(),
                        role,
                        jersey,
                        sanitizedProfile,
                        sanitizedPart
                ));
            }
        }

        return result;
    }

    private PreparedParticipant prepareSingleAthlete(
            AthleteInput input,
            ParticipantRole role,
            Long linkedUserId,
            Integer rawJersey,
            Map<String, Object> rawParticipantAttrs,
            List<TournamentRegistrationField> profileFields,
            List<TournamentRegistrationField> participantFields,
            boolean requireContact,
            boolean allowAnonymous,
            Sport sport,
            boolean usesJersey) {

        validateDateOfBirth(input.dateOfBirth(), input.fullName());
        ResolvedIdentity identity = identityResolver.resolve(
                input.email(), input.phone(), linkedUserId, requireContact, allowAnonymous);

        Map<String, Object> partMap = rawParticipantAttrs != null
                ? new LinkedHashMap<>(rawParticipantAttrs)
                : new LinkedHashMap<>();
        Integer jersey = resolveAndValidateJersey(rawJersey, partMap, sport, usesJersey, input.fullName());

        Map<String, Object> sanitizedProfile = fieldValidator.validateAndSanitize(
                profileFields, input.profileAttributes(), "Hồ sơ " + input.fullName());
        Map<String, Object> sanitizedPart = fieldValidator.validateAndSanitize(
                participantFields, partMap, "VĐV " + input.fullName());

        return new PreparedParticipant(
                input.fullName().trim(),
                identity,
                linkedUserId,
                normalizeGender(input.gender()),
                input.dateOfBirth(),
                role,
                jersey,
                sanitizedProfile,
                sanitizedPart
        );
    }

    private Integer resolveAndValidateJersey(
            Integer explicitJersey,
            Map<String, Object> participantAttrs,
            Sport sport,
            boolean usesJersey,
            String athleteName) {
        if (!usesJersey) {
            return null;
        }
        Integer jersey = explicitJersey;
        if (jersey == null && participantAttrs.get("jersey_number") != null) {
            try {
                jersey = Integer.parseInt(String.valueOf(participantAttrs.get("jersey_number")).trim());
            } catch (NumberFormatException ex) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Số áo của " + athleteName + " không hợp lệ");
            }
        }
        if (jersey == null) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Thành viên '" + athleteName + "' bắt buộc phải có số áo");
        }
        if (sport.getJerseyMin() != null && jersey < sport.getJerseyMin()
                || sport.getJerseyMax() != null && jersey > sport.getJerseyMax()) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Số áo của '" + athleteName + "' phải nằm trong khoảng "
                            + sport.getJerseyMin() + ".." + sport.getJerseyMax());
        }
        return jersey;
    }

    private void validateGenderRule(TournamentEvent event, List<PreparedParticipant> participants) {
        GenderRule rule = event.getGenderRule();
        if (rule == null || rule == GenderRule.ANY) {
            return;
        }
        if (rule == GenderRule.MALE_ONLY) {
            for (PreparedParticipant p : participants) {
                if (!"MALE".equals(p.gender)) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            "Nội dung '" + event.getName() + "' chỉ dành cho VĐV Nam (vi phạm: " + p.fullName + ")");
                }
            }
        } else if (rule == GenderRule.FEMALE_ONLY) {
            for (PreparedParticipant p : participants) {
                if (!"FEMALE".equals(p.gender)) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            "Nội dung '" + event.getName() + "' chỉ dành cho VĐV Nữ (vi phạm: " + p.fullName + ")");
                }
            }
        } else if (rule == GenderRule.MIXED) {
            long males = participants.stream().filter(p -> "MALE".equals(p.gender)).count();
            long females = participants.stream().filter(p -> "FEMALE".equals(p.gender)).count();
            if (males != 1 || females != 1) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Nội dung đôi nam nữ '" + event.getName() + "' bắt buộc gồm đúng 1 Nam và 1 Nữ");
            }
        }
    }

    private void validateDateOfBirth(LocalDate dob, String fullName) {
        if (dob != null && dob.isAfter(LocalDate.now())) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Ngày sinh của '" + fullName + "' không hợp lệ");
        }
    }

    private String normalizeGender(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String upper = raw.trim().toUpperCase();
        if (!upper.equals("MALE") && !upper.equals("FEMALE") && !upper.equals("OTHER")) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Giới tính không hợp lệ (chỉ chấp nhận MALE, FEMALE, OTHER)");
        }
        return upper;
    }

    private TournamentAthlete upsertTournamentAthlete(
            Long tournamentId, PreparedParticipant pp, Map<String, TournamentAthlete> cache) {
        String key = pp.identity.normalizedIdentity();
        if (cache.containsKey(key)) {
            return cache.get(key);
        }

        Optional<TournamentAthlete> existing = athleteRepository
                .findByTournamentIdAndNormalizedIdentity(tournamentId, key);

        TournamentAthlete athlete;
        if (existing.isPresent()) {
            athlete = existing.get();
            athlete.setFullName(pp.fullName);
            if (pp.identity.normalizedEmail() != null) athlete.setEmail(pp.identity.normalizedEmail());
            if (pp.identity.normalizedPhone() != null) athlete.setPhone(pp.identity.normalizedPhone());
            if (pp.gender != null) athlete.setGender(pp.gender);
            if (pp.dateOfBirth != null) athlete.setDateOfBirth(pp.dateOfBirth);
            if (athlete.getUserId() == null && pp.linkedUserId != null) athlete.setUserId(pp.linkedUserId);
            if (!pp.profileAttrs.isEmpty()) {
                athlete.setProfileAttributesJson(sportCatalogService.writeJson(pp.profileAttrs));
            }
            athlete = athleteRepository.save(athlete);
        } else {
            athlete = athleteRepository.save(TournamentAthlete.builder()
                    .tournamentId(tournamentId)
                    .userId(pp.linkedUserId)
                    .fullName(pp.fullName)
                    .identityType(pp.identity.identityType())
                    .normalizedIdentity(key)
                    .email(pp.identity.normalizedEmail())
                    .phone(pp.identity.normalizedPhone())
                    .gender(pp.gender)
                    .dateOfBirth(pp.dateOfBirth)
                    .profileAttributesJson(pp.profileAttrs.isEmpty() ? null : sportCatalogService.writeJson(pp.profileAttrs))
                    .build());
        }
        cache.put(key, athlete);
        return athlete;
    }

    private void saveFieldUniqueClaims(
            Long tournamentId,
            Long eventId,
            Long entryId,
            Long ownerAthleteId,
            List<TournamentRegistrationField> fields,
            Map<String, Object> sanitizedValues) {
        for (TournamentRegistrationField field : fields) {
            if (field.getUniqueScope() == null || field.getUniqueScope() == UniqueScope.NONE) {
                continue;
            }
            Object val = sanitizedValues.get(field.getFieldKey());
            if (val == null || String.valueOf(val).isBlank()) {
                continue;
            }
            Long scopeRefId = switch (field.getUniqueScope()) {
                case TEAM -> entryId;
                case EVENT -> eventId;
                case TOURNAMENT -> tournamentId;
                case NONE -> null;
            };
            if (scopeRefId == null) continue;

            String normalizedVal = String.valueOf(val).trim().toLowerCase();
            saveUniqueClaim(tournamentId, entryId, ownerAthleteId, field.getUniqueScope(), scopeRefId,
                    field.getFieldKey(), normalizedVal, field.getLabel() + " = '" + val + "'");
        }
    }

    private void saveUniqueClaim(
            Long tournamentId,
            Long entryId,
            Long ownerAthleteId,
            UniqueScope uniqueScope,
            Long scopeRefId,
            String fieldKey,
            String normalizedValue,
            String displayLabel) {
        Optional<RegistrationUniqueClaim> existing = uniqueClaimRepository
                .findByTournamentIdAndUniqueScopeAndScopeRefIdAndFieldKeyAndNormalizedValueAndActiveGuard(
                        tournamentId, uniqueScope, scopeRefId, fieldKey, normalizedValue,
                        RegistrationUniqueClaim.ACTIVE_GUARD_VALUE);
        if (existing.isPresent()) {
            // Same athlete registering multiple events in the same tournament may reuse their own profile unique value
            if (uniqueScope == UniqueScope.TOURNAMENT
                    && ownerAthleteId != null
                    && participantRepository.existsByEntryIdAndAthleteIdAndActiveGuard(
                            existing.get().getEntryId(), ownerAthleteId,
                            RegistrationEntryParticipant.ACTIVE_GUARD_VALUE)) {
                return;
            }
            throw new AppException(ErrorCode.CONFLICT,
                    displayLabel + " đã được sử dụng trong phạm vi " + uniqueScope);
        }
        uniqueClaimRepository.save(RegistrationUniqueClaim.builder()
                .tournamentId(tournamentId)
                .entryId(entryId)
                .uniqueScope(uniqueScope)
                .scopeRefId(scopeRefId)
                .fieldKey(fieldKey)
                .normalizedValue(normalizedValue)
                .activeGuard(RegistrationUniqueClaim.ACTIVE_GUARD_VALUE)
                .build());
    }

    private String buildAthleteSnapshotJson(TournamentAthlete athlete, PreparedParticipant pp) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("fullName", pp.fullName);
        snapshot.put("identityType", athlete.getIdentityType().name());
        snapshot.put("email", athlete.getEmail());
        snapshot.put("phone", athlete.getPhone());
        snapshot.put("gender", pp.gender);
        snapshot.put("dateOfBirth", pp.dateOfBirth != null ? pp.dateOfBirth.toString() : null);
        snapshot.put("profileAttributes", pp.profileAttrs);
        return sportCatalogService.writeJson(snapshot);
    }

    private Map<FieldScope, List<TournamentRegistrationField>> groupActiveFields(Long tournamentId) {
        Map<FieldScope, List<TournamentRegistrationField>> map = new EnumMap<>(FieldScope.class);
        List<TournamentRegistrationField> fields = fieldRepository
                .findByTournamentIdAndArchivedFalseAndEnabledTrueOrderByScopeAscDisplayOrderAscIdAsc(tournamentId);
        for (TournamentRegistrationField f : fields) {
            map.computeIfAbsent(f.getScope(), k -> new ArrayList<>()).add(f);
        }
        return map;
    }

    private boolean isRegistrationOpen(Tournament tournament) {
        if (tournament.isLocked()) return false;
        return "REGISTRATION".equalsIgnoreCase(tournament.getStatus())
                || "DRAFT".equalsIgnoreCase(tournament.getStatus());
    }

    private TournamentEvent requireEvent(Long eventId, Long tournamentId) {
        return eventRepository.findByIdAndTournamentId(eventId, tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy nội dung thi đấu"));
    }

    private RegistrationDetailResponse buildRegistrationDetail(Registration reg) {
        List<RegistrationEntry> entries = entryRepository.findAllWithEventByRegistrationIdIn(List.of(reg.getId()));
        List<Long> entryIds = entries.stream().map(RegistrationEntry::getId).toList();
        Map<Long, List<RegistrationEntryParticipant>> participantsByEntry = entryIds.isEmpty()
                ? Map.of()
                : participantRepository.findAllWithAthleteByEntryIdIn(entryIds)
                        .stream()
                        .collect(Collectors.groupingBy(RegistrationEntryParticipant::getEntryId));

        List<RegistrationEntryDetailResponse> entryDtos = entries.stream()
                .sorted(Comparator.comparing(RegistrationEntry::getId))
                .map(e -> toEntryResponse(e, e.getEvent(), participantsByEntry.getOrDefault(e.getId(), List.of())))
                .toList();

        return toRegistrationResponse(reg, entryDtos);
    }

    private RegistrationEntryDetailResponse buildEntryDetail(RegistrationEntry entry, TournamentEvent event) {
        List<RegistrationEntryParticipant> participants =
                participantRepository.findAllWithAthleteByEntryIdIn(List.of(entry.getId()));
        return toEntryResponse(entry, event, participants);
    }

    private RegistrationDetailResponse toRegistrationResponse(
            Registration reg, List<RegistrationEntryDetailResponse> entries) {
        return new RegistrationDetailResponse(
                reg.getId(),
                reg.getTournamentId(),
                reg.getSubmittedByUserId(),
                reg.getContactName(),
                reg.getContactEmail(),
                reg.getContactPhone(),
                reg.getStatus(),
                reg.getIdempotencyKey(),
                reg.getCreatedAt(),
                reg.getUpdatedAt(),
                entries
        );
    }

    private RegistrationEntryDetailResponse toEntryResponse(
            RegistrationEntry e, TournamentEvent event, List<RegistrationEntryParticipant> participants) {
        List<ParticipantResponse> participantDtos = participants.stream()
                .map(p -> {
                    TournamentAthlete a = p.getAthlete();
                    return new ParticipantResponse(
                            p.getId(),
                            p.getAthleteId(),
                            a != null ? a.getFullName() : null,
                            a != null ? a.getIdentityType() : null,
                            a != null ? a.getGender() : null,
                            a != null ? a.getDateOfBirth() : null,
                            p.getRole(),
                            p.getJerseyNumber(),
                            sportCatalogService.parseJsonMap(p.getParticipantAttributesJson()),
                            sportCatalogService.parseJsonMap(p.getAthleteSnapshotJson()),
                            p.getSnapshotLockedAt(),
                            p.getActiveGuard() != null
                    );
                })
                .toList();

        return new RegistrationEntryDetailResponse(
                e.getId(),
                e.getRegistrationId(),
                e.getTournamentId(),
                e.getEventId(),
                event != null ? event.getEventCode() : null,
                event != null ? event.getName() : null,
                event != null ? event.getParticipationType() : null,
                e.getTeamId(),
                e.getEntryName(),
                e.getStatus(),
                sportCatalogService.parseJsonMap(e.getAttributesJson()),
                e.getReviewNote(),
                e.getReviewedBy(),
                e.getReviewedAt(),
                e.getCreatedAt(),
                participantDtos
        );
    }
}
