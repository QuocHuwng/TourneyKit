package com.tourneykit.modules.match.service;

import com.tourneykit.common.exception.AppException;
import com.tourneykit.common.exception.ErrorCode;
import com.tourneykit.modules.match.dto.MatchResultDtos.SetScoreDto;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Pure domain validator & winner resolver for match results.
 * Enforces score integrity, set-score rules, penalty rules, and draw rules
 * according to stage type and sport configuration.
 */
@Component
public class MatchResultEvaluator {

    private static final Set<String> VALID_OUTCOMES = Set.of(
            "NORMAL", "WALKOVER_A", "WALKOVER_B", "FORFEIT_A", "FORFEIT_B"
    );

    private static final Set<String> NO_DRAW_SPORTS = Set.of(
            "BADMINTON", "VOLLEYBALL", "PICKLEBALL", "BASKETBALL", "ESPORTS"
    );

    public record EvaluationOutcome(
            int scoreA,
            int scoreB,
            Integer penaltyScoreA,
            Integer penaltyScoreB,
            String outcomeType,
            Long winnerTeamId
    ) {}

    public EvaluationOutcome evaluate(
            Long teamAId,
            Long teamBId,
            Integer scoreA,
            Integer scoreB,
            Integer penaltyScoreA,
            Integer penaltyScoreB,
            List<SetScoreDto> setScores,
            String rawOutcomeType,
            Long requestedWinnerTeamId,
            String stageType,
            String sportCode) {
        if (teamAId == null || teamBId == null) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Trận đấu chưa xác định đủ hai đội thi đấu, không thể nhập kết quả");
        }
        if (teamAId.equals(teamBId)) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Hai đội thi đấu không hợp lệ (trùng nhau)");
        }
        if (scoreA == null || scoreB == null || scoreA < 0 || scoreB < 0) {
            throw new AppException(ErrorCode.BAD_REQUEST, "Điểm số phải là số nguyên không âm");
        }

        String outcomeType = (rawOutcomeType == null || rawOutcomeType.isBlank())
                ? "NORMAL"
                : rawOutcomeType.trim().toUpperCase();
        if (!VALID_OUTCOMES.contains(outcomeType)) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Loại kết quả không hợp lệ: " + outcomeType
                            + " (hỗ trợ: NORMAL, WALKOVER_A, WALKOVER_B, FORFEIT_A, FORFEIT_B)");
        }

        if (setScores != null && !setScores.isEmpty()) {
            for (SetScoreDto s : setScores) {
                if (s.setNumber() < 1 || s.scoreA() < 0 || s.scoreB() < 0) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            "Điểm set #" + s.setNumber() + " không hợp lệ");
                }
                if (s.scoreA() == s.scoreB()) {
                    throw new AppException(ErrorCode.BAD_REQUEST,
                            "Điểm set #" + s.setNumber() + " không thể hòa (" + s.scoreA() + "-" + s.scoreB() + ")");
                }
            }
        }

        if ((penaltyScoreA != null) != (penaltyScoreB != null)) {
            throw new AppException(ErrorCode.BAD_REQUEST,
                    "Phải nhập đầy đủ điểm loạt penalty/tie-break cho cả hai đội");
        }
        if (penaltyScoreA != null) {
            if (penaltyScoreA < 0 || penaltyScoreB < 0) {
                throw new AppException(ErrorCode.BAD_REQUEST, "Điểm penalty không được âm");
            }
            if (!scoreA.equals(scoreB)) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Chỉ được nhập điểm penalty/tie-break khi tỉ số chính thức đang hòa");
            }
            if (penaltyScoreA.equals(penaltyScoreB)) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Loạt penalty/tie-break phải phân định được đội thắng (không thể hòa)");
            }
        }

        Long winnerTeamId;
        switch (outcomeType) {
            case "WALKOVER_A", "FORFEIT_B" -> winnerTeamId = teamAId;
            case "WALKOVER_B", "FORFEIT_A" -> winnerTeamId = teamBId;
            default -> {
                if (scoreA > scoreB) {
                    winnerTeamId = teamAId;
                } else if (scoreB > scoreA) {
                    winnerTeamId = teamBId;
                } else if (penaltyScoreA != null) {
                    winnerTeamId = penaltyScoreA > penaltyScoreB ? teamAId : teamBId;
                } else {
                    boolean knockout = "KNOCKOUT".equalsIgnoreCase(stageType);
                    boolean sportDisallowsDraw = sportCode != null
                            && NO_DRAW_SPORTS.contains(sportCode.trim().toUpperCase());
                    if (knockout || sportDisallowsDraw) {
                        throw new AppException(ErrorCode.BAD_REQUEST,
                                knockout
                                        ? "Trận loại trực tiếp (Knock-out) không cho phép hòa; vui lòng nhập tỉ số phân thắng bại hoặc loạt penalty"
                                        : "Môn " + sportCode + " không cho phép kết quả hòa");
                    }
                    winnerTeamId = null;
                }
            }
        }

        if (requestedWinnerTeamId != null) {
            if (!requestedWinnerTeamId.equals(teamAId) && !requestedWinnerTeamId.equals(teamBId)) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Đội thắng chỉ định không thuộc trận đấu này");
            }
            if (winnerTeamId != null && !requestedWinnerTeamId.equals(winnerTeamId)) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Đội thắng chỉ định không khớp với tỉ số/loại kết quả đã nhập");
            }
            if (winnerTeamId == null) {
                throw new AppException(ErrorCode.BAD_REQUEST,
                        "Trận đấu có tỉ số hòa không thể chỉ định đội thắng");
            }
        }

        return new EvaluationOutcome(scoreA, scoreB, penaltyScoreA, penaltyScoreB, outcomeType, winnerTeamId);
    }

    public String normalizeNextSlot(String rawSlot) {
        if (rawSlot == null || rawSlot.isBlank()) {
            return null;
        }
        String normalized = rawSlot.trim().toUpperCase();
        if ("TEAM_A".equals(normalized) || "A".equals(normalized)) {
            return "TEAM_A";
        }
        if ("TEAM_B".equals(normalized) || "B".equals(normalized)) {
            return "TEAM_B";
        }
        return null;
    }
}
