package com.tourneykit.modules.ai.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.AiChatRequest;
import com.tourneykit.modules.ai.dto.AiAssistantDtos.AiChatResponse;
import com.tourneykit.modules.ai.dto.AiFoundationDtos.AiFeatureType;
import com.tourneykit.modules.ai.service.AiGatewayService.AiGatewayRequest;
import com.tourneykit.modules.ai.service.AiGatewayService.AiGatewayResult;
import com.tourneykit.modules.auth.entity.User;
import com.tourneykit.modules.auth.repository.UserRepository;
import com.tourneykit.modules.match.dto.MatchResultDtos.MatchWithResultDto;
import com.tourneykit.modules.match.entity.Match;
import com.tourneykit.modules.match.entity.MatchResult;
import com.tourneykit.modules.match.repository.MatchRepository;
import com.tourneykit.modules.match.repository.MatchResultRepository;
import com.tourneykit.modules.standing.dto.StandingsDtos.GroupStandingDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.StandingRowDto;
import com.tourneykit.modules.standing.dto.StandingsDtos.TournamentStandingsResponse;
import com.tourneykit.modules.standing.service.StandingsService;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.team.repository.TeamRepository;
import com.tourneykit.modules.tournament.entity.Tournament;
import com.tourneykit.modules.tournament.entity.Venue;
import com.tourneykit.modules.tournament.repository.TournamentRepository;
import com.tourneykit.modules.tournament.repository.VenueRepository;
import com.tourneykit.modules.tournament.service.PublicTournamentViewService;
import com.tourneykit.modules.tournament.service.PublicTournamentViewService.PublicEventSummaryDto;
import com.tourneykit.modules.tournament.service.PublicTournamentViewService.PublicTeamSummaryDto;
import com.tourneykit.security.rbac.TournamentAccessGuard;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * T25 — AI Assistant Chat with strict RBAC isolation.
 * - Public endpoint reads ONLY published tournament data, APPROVED team names (zero PII),
 *   and CONFIRMED match results/standings.
 * - Organizer endpoint requires TournamentAccessGuard.requireOrganizerOrAdmin and adds
 *   operational aggregates (counts, venue config, schedule progress) — still zero PII.
 */
@Service
@RequiredArgsConstructor
public class AiAssistantService {

    private static final String PUBLIC_SYSTEM_PROMPT = """
            Bạn là Trợ lý AI công khai của giải đấu thể thao TourneyKit.
            Hãy trả lời ngắn gọn, chính xác bằng tiếng Việt dựa CHỈ trên dữ liệu công khai được cung cấp.
            Nếu người dùng hỏi thông tin nội bộ (email, số điện thoại, hồ sơ chờ duyệt, kết quả nháp chưa xác nhận),
            hãy từ chối lịch sự theo quy định phân quyền RBAC.
            """;

    private static final String ORGANIZER_SYSTEM_PROMPT = """
            Bạn là Trợ lý AI vận hành dành cho Ban tổ chức giải đấu TourneyKit (chế độ READ-ONLY).
            Hãy trả lời ngắn gọn, chính xác bằng tiếng Việt dựa CHỈ trên dữ liệu giải đấu được cung cấp.
            Bạn chỉ giải thích và đề xuất, KHÔNG tự ý chỉnh sửa dữ liệu hay thay đổi lịch/kết quả.
            """;

    private final TournamentRepository tournamentRepository;
    private final UserRepository userRepository;
    private final VenueRepository venueRepository;
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final MatchResultRepository matchResultRepository;
    private final PublicTournamentViewService publicViewService;
    private final StandingsService standingsService;
    private final TournamentAccessGuard accessGuard;
    private final AiGatewayService aiGatewayService;

    @Transactional(readOnly = true)
    public AiChatResponse chatPublic(String tournamentCode, AiChatRequest req, Authentication auth) {
        Tournament tournament = tournamentRepository.findByCodeIgnoreCase(tournamentCode)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));
        if ("DRAFT".equalsIgnoreCase(tournament.getStatus())) {
            throw new AppException(ErrorCode.NOT_FOUND, "Giải đấu chưa được công bố");
        }

        Long userId = resolveOptionalUserId(auth);

        List<PublicEventSummaryDto> events = publicViewService.listPublicEvents(tournamentCode);
        List<PublicTeamSummaryDto> teams = publicViewService.listPublicApprovedTeams(tournamentCode, req.eventId());
        List<MatchWithResultDto> matches = publicViewService.listPublicMatches(tournamentCode, req.eventId());
        TournamentStandingsResponse standings = publicViewService.getPublicStandings(
                tournamentCode, req.eventId(), null);

        String context = buildPublicContext(tournament, events, teams, matches, standings);

        AiGatewayResult res = aiGatewayService.execute(new AiGatewayRequest(
                AiFeatureType.QA_ASSISTANT,
                userId,
                tournament.getId(),
                PUBLIC_SYSTEM_PROMPT,
                req.question(),
                context,
                true
        ));

        String answer = "OFFLINE_FALLBACK".equals(res.providerMode())
                ? buildOfflinePublicSummary(tournament, teams, matches, standings)
                : res.text();

        return new AiChatResponse(
                answer,
                "PUBLIC_SPECTATOR",
                res.providerMode(),
                res.cacheHit(),
                res.promptTokens(),
                res.completionTokens(),
                List.of("Thông tin giải công khai", "Lịch & Kết quả đã xác nhận", "Bảng xếp hạng chính thức")
        );
    }

    @Transactional(readOnly = true)
    public AiChatResponse chatOrganizer(Long tournamentId, AiChatRequest req, String userEmail) {
        User actor = accessGuard.requireOrganizerOrAdmin(tournamentId, userEmail);
        Tournament tournament = tournamentRepository.findById(tournamentId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND, "Không tìm thấy giải đấu"));

        List<Venue> venues = venueRepository.findByTournamentIdAndActiveTrueOrderByIdAsc(tournamentId);
        List<Team> allTeams = teamRepository.findByTournamentIdOrderByCreatedAtDesc(tournamentId);
        List<Match> matches = req.eventId() != null
                ? matchRepository.findByTournamentIdAndEventIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(
                        tournamentId, req.eventId())
                : matchRepository.findByTournamentIdOrderByStageIdAscRoundNumberAscMatchOrderAscIdAsc(tournamentId);

        List<Long> matchIds = matches.stream().map(Match::getId).toList();
        Map<Long, MatchResult> results = matchIds.isEmpty()
                ? Map.of()
                : matchResultRepository.findByMatchIdIn(matchIds).stream()
                        .collect(Collectors.toMap(MatchResult::getMatchId, r -> r, (a, b) -> a));

        TournamentStandingsResponse standings = standingsService.getStandings(
                tournamentId, req.eventId(), null, userEmail);

        String context = buildOrganizerContext(tournament, venues, allTeams, matches, results, standings);

        AiGatewayResult res = aiGatewayService.execute(new AiGatewayRequest(
                AiFeatureType.QA_ASSISTANT,
                actor.getId(),
                tournamentId,
                ORGANIZER_SYSTEM_PROMPT,
                req.question(),
                context,
                true
        ));

        String answer = "OFFLINE_FALLBACK".equals(res.providerMode())
                ? buildOfflineOrganizerSummary(tournament, venues, allTeams, matches, results)
                : res.text();

        return new AiChatResponse(
                answer,
                "ORGANIZER",
                res.providerMode(),
                res.cacheHit(),
                res.promptTokens(),
                res.completionTokens(),
                List.of("Cấu hình giải BTC", "Thống kê đăng ký (ẩn PII)", "Lịch đấu & Kết quả", "Bảng xếp hạng")
        );
    }

    private Long resolveOptionalUserId(Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            return null;
        }
        return userRepository.findByEmailIgnoreCase(auth.getName()).map(User::getId).orElse(null);
    }

    private String buildPublicContext(
            Tournament t,
            List<PublicEventSummaryDto> events,
            List<PublicTeamSummaryDto> teams,
            List<MatchWithResultDto> matches,
            TournamentStandingsResponse standings) {
        StringBuilder sb = new StringBuilder();
        sb.append("Giải đấu: ").append(t.getTitle())
                .append(" | Môn: ").append(t.getSport())
                .append(" | Trạng thái: ").append(t.getStatus())
                .append(" | Thời gian: ").append(t.getStartDate()).append(" -> ").append(t.getEndDate()).append("\n");
        sb.append("Nội dung (").append(events.size()).append("): ")
                .append(events.stream().map(PublicEventSummaryDto::name).collect(Collectors.joining(", "))).append("\n");
        sb.append("Đội đã duyệt (").append(teams.size()).append("): ")
                .append(teams.stream().limit(32).map(PublicTeamSummaryDto::name).collect(Collectors.joining(", "))).append("\n");

        sb.append("Trận đấu (tối đa 25 trận gần nhất):\n");
        matches.stream().filter(m -> !m.bye()).limit(25).forEach(m -> {
            sb.append("- ").append(m.matchCode()).append(": ").append(m.teamAName())
                    .append(" vs ").append(m.teamBName());
            if (m.scheduledDate() != null) {
                sb.append(" | ").append(m.scheduledDate()).append(" ").append(m.scheduledStartTime())
                        .append(" @ ").append(m.venueName());
            }
            if ("CONFIRMED".equalsIgnoreCase(m.resultStatus()) && m.scoreA() != null) {
                sb.append(" | Tỉ số chính thức: ").append(m.scoreA()).append("-").append(m.scoreB());
            }
            sb.append("\n");
        });

        appendStandingsContext(sb, standings);
        return sb.toString();
    }

    private String buildOrganizerContext(
            Tournament t,
            List<Venue> venues,
            List<Team> allTeams,
            List<Match> matches,
            Map<Long, MatchResult> results,
            TournamentStandingsResponse standings) {
        long approved = allTeams.stream().filter(tm -> "APPROVED".equalsIgnoreCase(tm.getRegistrationStatus())).count();
        long pending = allTeams.stream().filter(tm -> "PENDING".equalsIgnoreCase(tm.getRegistrationStatus())).count();
        long rejected = allTeams.stream().filter(tm -> "REJECTED".equalsIgnoreCase(tm.getRegistrationStatus())).count();
        long scheduled = matches.stream().filter(m -> !m.isBye() && m.getVenueId() != null).count();
        long unscheduled = matches.stream().filter(m -> !m.isBye() && m.getVenueId() == null).count();
        long completed = matches.stream().filter(m -> "COMPLETED".equalsIgnoreCase(m.getStatus())).count();
        long draftResults = results.values().stream()
                .filter(r -> "DRAFT".equalsIgnoreCase(r.getResultStatus())).count();

        StringBuilder sb = new StringBuilder();
        sb.append("Giải BTC: ").append(t.getTitle())
                .append(" | Môn: ").append(t.getSport())
                .append(" | Trạng thái: ").append(t.getStatus())
                .append(" | Thời lượng: ").append(t.getMatchDurationMinutes()).append("p")
                .append(" | Nghỉ tối thiểu: ").append(t.getMinRestMinutes()).append("p")
                .append(" | Tối đa/ngày: ").append(t.getMaxMatchesPerDay()).append("\n");
        sb.append("Sân hoạt động (").append(venues.size()).append("): ")
                .append(venues.stream().map(Venue::getName).collect(Collectors.joining(", "))).append("\n");
        sb.append("Đăng ký đội: APPROVED=").append(approved)
                .append(", PENDING=").append(pending)
                .append(", REJECTED=").append(rejected).append("\n");
        sb.append("Trận đấu: tổng=").append(matches.size())
                .append(", đã xếp lịch=").append(scheduled)
                .append(", chưa xếp=").append(unscheduled)
                .append(", hoàn thành=").append(completed)
                .append(", kết quả nháp chờ xác nhận=").append(draftResults).append("\n");
        appendStandingsContext(sb, standings);
        return sb.toString();
    }

    private void appendStandingsContext(StringBuilder sb, TournamentStandingsResponse standings) {
        if (standings == null || standings.groups().isEmpty()) return;
        sb.append("Bảng xếp hạng:\n");
        for (GroupStandingDto g : standings.groups()) {
            sb.append("  [").append(g.groupName()).append("] ");
            for (StandingRowDto r : g.rows()) {
                sb.append("#").append(r.rank()).append(" ").append(r.teamName())
                        .append(" (").append(r.points()).append("đ, Tr:").append(r.played())
                        .append(", HS:").append(r.goalDiff()).append("); ");
            }
            sb.append("\n");
        }
    }

    private String buildOfflinePublicSummary(
            Tournament t,
            List<PublicTeamSummaryDto> teams,
            List<MatchWithResultDto> matches,
            TournamentStandingsResponse standings) {
        long confirmed = matches.stream().filter(m -> "CONFIRMED".equalsIgnoreCase(m.resultStatus())).count();
        long scheduled = matches.stream().filter(m -> !m.bye() && m.scheduledDate() != null).count();
        String topLine = "";
        if (standings != null && !standings.groups().isEmpty() && !standings.groups().get(0).rows().isEmpty()) {
            StandingRowDto top = standings.groups().get(0).rows().get(0);
            topLine = " Đội dẫn đầu " + standings.groups().get(0).groupName()
                    + ": " + top.teamName() + " (" + top.points() + " điểm).";
        }
        return "[Chế độ dự phòng] Giải " + t.getTitle() + " hiện có " + teams.size()
                + " đội được duyệt, " + scheduled + " trận đã xếp lịch và " + confirmed
                + " trận đã xác nhận kết quả." + topLine;
    }

    private String buildOfflineOrganizerSummary(
            Tournament t,
            List<Venue> venues,
            List<Team> allTeams,
            List<Match> matches,
            Map<Long, MatchResult> results) {
        long approved = allTeams.stream().filter(tm -> "APPROVED".equalsIgnoreCase(tm.getRegistrationStatus())).count();
        long pending = allTeams.stream().filter(tm -> "PENDING".equalsIgnoreCase(tm.getRegistrationStatus())).count();
        long unscheduled = matches.stream().filter(m -> !m.isBye() && m.getVenueId() == null).count();
        long draftRes = results.values().stream().filter(r -> "DRAFT".equalsIgnoreCase(r.getResultStatus())).count();
        return "[Chế độ dự phòng BTC] Giải " + t.getTitle() + " có " + venues.size() + " sân hoạt động, "
                + approved + " đội đã duyệt (" + pending + " chờ duyệt), " + unscheduled
                + " trận chưa xếp lịch và " + draftRes + " kết quả nháp đang chờ xác nhận.";
    }
}
