package com.tourneykit.modules.tournament.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.infrastructure.audit.AuditLog;
import com.tourneykit.infrastructure.audit.AuditLogRepository;
import com.tourneykit.infrastructure.audit.AuditService;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment;
import com.tourneykit.modules.auth.entity.TournamentRoleAssignment.RoleType;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.TournamentRoleRepository;
import com.tourneykit.modules.registration.service.TournamentConfigCloneService;
import com.tourneykit.modules.sport.entity.Sport;
import com.tourneykit.modules.sport.service.SportCatalogService;
import com.tourneykit.modules.standing.entity.RankingRule;
import com.tourneykit.modules.standing.repository.RankingRuleRepository;
import com.tourneykit.modules.tournament.dto.CreateTournamentRequest;
import com.tourneykit.modules.tournament.dto.TournamentResponse;
import com.tourneykit.modules.tournament.dto.UpdateTournamentSettingsRequest;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.text.Normalizer;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TournamentService {

    private final TournamentRepository tournamentRepository;
    private final VenueRepository venueRepository;
    private final RankingRuleRepository rankingRuleRepository;
    private final TournamentRoleRepository tournamentRoleRepository;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;
    private final TournamentAccessGuard accessGuard;
    private final SportCatalogService sportCatalogService;
    private final TournamentConfigCloneService tournamentConfigCloneService;

    @Transactional
    public TournamentResponse createTournament(CreateTournamentRequest req, String creatorEmail) {
        User creator = accessGuard.requireUser(creatorEmail);

        LocalTime start = req.timeWindowStart() != null ? req.timeWindowStart() : LocalTime.of(8, 0);
        LocalTime end = req.timeWindowEnd() != null ? req.timeWindowEnd() : LocalTime.of(18, 0);
        if (!start.isBefore(end)) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Khung giờ bắt đầu phải trước khung giờ kết thúc");
        }

        String visibility = "INTERNAL".equalsIgnoreCase(req.visibility()) ? "INTERNAL" : "PUBLIC";
        String format = req.format() != null && !req.format().isBlank()
                ? req.format().toUpperCase()
                : "GROUP_KNOCKOUT";

        String suffix = UUID.randomUUID().toString().substring(0, 6).toLowerCase();
        String slug = toSlug(req.title()) + "-" + suffix;
        String inviteCode = "TK-" + suffix.toUpperCase();

        Sport resolvedSport = null;
        String sportName;
        if (req.sportId() != null) {
            resolvedSport = sportCatalogService.requireActiveSport(req.sportId());
            sportName = resolvedSport.getName();
        } else {
            if (req.sport() == null || req.sport().isBlank()) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Môn thể thao không được để trống");
            }
            sportName = req.sport().trim();
            resolvedSport = sportCatalogService.findByNameOrCode(sportName).orElse(null);
        }

        boolean allowMultiEvent = req.allowMultiEventRegistration() != null
                ? req.allowMultiEventRegistration()
                : (resolvedSport != null && resolvedSport.isAllowMultiEventDefault());
        int maxEventsPerAthlete = req.maxEventsPerAthlete() != null ? req.maxEventsPerAthlete() : 3;

        Tournament saved = tournamentRepository.save(Tournament.builder()
                .code(slug)
                .inviteCode(inviteCode)
                .title(req.title().trim())
                .sport(sportName)
                .sportId(resolvedSport != null ? resolvedSport.getId() : null)
                .allowMultiEventRegistration(allowMultiEvent)
                .maxEventsPerAthlete(maxEventsPerAthlete)
                .description(req.description())
                .venueAddress(req.venueAddress())
                .startDate(req.startDate())
                .endDate(req.endDate())
                .visibility(visibility)
                .format(format)
                .status("REGISTRATION")
                .timeWindowStart(start)
                .timeWindowEnd(end)
                .matchDurationMinutes(req.matchDurationMinutes() != null ? req.matchDurationMinutes() : 45)
                .minRestMinutes(req.minRestMinutes() != null ? req.minRestMinutes() : 30)
                .maxMatchesPerDay(req.maxMatchesPerDay() != null ? req.maxMatchesPerDay() : 3)
                .locked(false)
                .createdBy(creator.getId())
                .build());

        List<String> venueNames = (req.venueNames() != null && !req.venueNames().isEmpty())
                ? req.venueNames()
                : List.of("Sân 1", "Sân 2");
        for (String name : venueNames) {
            venueRepository.save(Venue.builder()
                    .tournamentId(saved.getId())
                    .name(name.trim())
                    .active(true)
                    .build());
        }

        rankingRuleRepository.save(RankingRule.builder()
                .tournamentId(saved.getId())
                .pointsWin(req.pointsWin() != null ? req.pointsWin() : 3)
                .pointsDraw(req.pointsDraw() != null ? req.pointsDraw() : 1)
                .pointsLoss(req.pointsLoss() != null ? req.pointsLoss() : 0)
                .build());

        tournamentRoleRepository.save(TournamentRoleAssignment.builder()
                .tournamentId(saved.getId())
                .userId(creator.getId())
                .role(RoleType.ORGANIZER)
                .build());

        if (resolvedSport != null) {
            tournamentConfigCloneService.cloneFromSport(saved, resolvedSport, true);
        }

        auditService.record(saved.getId(), creator, "Tạo giải đấu mới", "TOURNAMENT",
                String.valueOf(saved.getId()), "INFO");

        return toResponse(saved);
    }

    public List<TournamentResponse> listPublicTournaments(String query, String statusFilter, String sport) {
        List<Tournament> publicList = tournamentRepository
                .findByVisibilityAndStatusNotOrderByCreatedAtDesc("PUBLIC", "DRAFT");

        return publicList.stream()
                .filter(t -> query == null || query.isBlank()
                        || t.getTitle().toLowerCase().contains(query.toLowerCase())
                        || (t.getVenueAddress() != null
                            && t.getVenueAddress().toLowerCase().contains(query.toLowerCase())))
                .filter(t -> sport == null || sport.isBlank() || t.getSport().equalsIgnoreCase(sport))
                .filter(t -> matchesPublicStatusFilter(t.getStatus(), statusFilter))
                .map(this::toResponse)
                .toList();
    }

    public TournamentResponse getPublicByCode(String code) {
        Tournament t = tournamentRepository.findByCodeIgnoreCase(code)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));
        if ("DRAFT".equalsIgnoreCase(t.getStatus())) {
            throw new AppException(ErrorCode.NOT_FOUND, "Giải đấu chưa được công bố");
        }
        return toResponse(t);
    }

    public List<TournamentResponse> listMyTournaments(String userEmail) {
        User user = accessGuard.requireUser(userEmail);
        List<Long> ids = tournamentRoleRepository.findByUserIdAndRole(user.getId(), RoleType.ORGANIZER)
                .stream()
                .map(TournamentRoleAssignment::getTournamentId)
                .toList();
        if (ids.isEmpty()) return List.of();
        return tournamentRepository.findByIdInOrderByCreatedAtDesc(ids)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public TournamentResponse getForOrganizer(Long tournamentId, String userEmail) {
        accessGuard.requireOrganizer(tournamentId, userEmail);
        Tournament t = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));
        return toResponse(t);
    }

    @Transactional
    public TournamentResponse updateSettings(
            Long tournamentId, UpdateTournamentSettingsRequest req, String userEmail) {
        User organizer = accessGuard.requireOrganizer(tournamentId, userEmail);
        Tournament t = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        if (req.venueAddress() != null) t.setVenueAddress(req.venueAddress().trim());
        if (req.visibility() != null) {
            t.setVisibility("INTERNAL".equalsIgnoreCase(req.visibility()) ? "INTERNAL" : "PUBLIC");
        }
        if (req.status() != null && !req.status().isBlank()) {
            t.setStatus(req.status().toUpperCase());
        }
        if (req.locked() != null) {
            t.setLocked(req.locked());
        }

        Tournament saved = tournamentRepository.save(t);
        auditService.record(saved.getId(), organizer, "Cập nhật cài đặt giải đấu",
                "TOURNAMENT", String.valueOf(saved.getId()),
                req.locked() != null ? "CRITICAL" : "WARNING");
        return toResponse(saved);
    }

    public List<AuditLog> getAuditLogs(Long tournamentId, String userEmail) {
        accessGuard.requireOrganizer(tournamentId, userEmail);
        return auditLogRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId);
    }

    private boolean matchesPublicStatusFilter(String status, String filter) {
        if (filter == null || filter.isBlank() || "ALL".equalsIgnoreCase(filter)) return true;
        if ("UPCOMING".equalsIgnoreCase(filter)) {
            return "REGISTRATION".equalsIgnoreCase(status) || "DRAWN".equalsIgnoreCase(status);
        }
        return status.equalsIgnoreCase(filter);
    }

    private TournamentResponse toResponse(Tournament t) {
        List<String> venues = venueRepository.findByTournamentIdOrderByIdAsc(t.getId())
                .stream()
                .map(Venue::getName)
                .toList();
        return new TournamentResponse(
                t.getId(), t.getCode(), t.getInviteCode(), t.getTitle(), t.getSport(),
                t.getSportId(), t.isAllowMultiEventRegistration(), t.getMaxEventsPerAthlete(),
                t.getDescription(), t.getVenueAddress(), t.getStartDate(), t.getEndDate(),
                t.getVisibility(), t.getFormat(), t.getStatus(),
                t.getTimeWindowStart(), t.getTimeWindowEnd(),
                t.getMatchDurationMinutes(), t.getMinRestMinutes(), t.getMaxMatchesPerDay(),
                t.isLocked(), venues
        );
    }

    private String toSlug(String input) {
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("[\\p{InCombiningDiacriticalMarks}]", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return normalized.isBlank() ? "tourney" : normalized.substring(0, Math.min(normalized.length(), 40));
    }
}
