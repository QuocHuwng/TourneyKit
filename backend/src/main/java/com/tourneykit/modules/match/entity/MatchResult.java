package com.tourneykit.modules.match.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "results",
        uniqueConstraints = @UniqueConstraint(name = "uk_results_match", columnNames = "match_id")
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MatchResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "match_id", nullable = false)
    private Long matchId;

    @JsonIgnore
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "match_id", insertable = false, updatable = false)
    private Match match;

    @Column(name = "score_a", nullable = false)
    @Builder.Default
    private int scoreA = 0;

    @Column(name = "score_b", nullable = false)
    @Builder.Default
    private int scoreB = 0;

    @Column(name = "penalty_score_a")
    private Integer penaltyScoreA;

    @Column(name = "penalty_score_b")
    private Integer penaltyScoreB;

    @Column(name = "winner_team_id")
    private Long winnerTeamId;

    @Column(name = "outcome_type", nullable = false, length = 30)
    @Builder.Default
    private String outcomeType = "NORMAL";

    @Column(name = "result_status", nullable = false, length = 20)
    @Builder.Default
    private String resultStatus = "DRAFT";

    @Column(name = "set_scores_json", columnDefinition = "TEXT")
    private String setScoresJson;

    @Column(length = 300)
    private String note;

    @Column(name = "recorded_by")
    private Long recordedBy;

    @Column(name = "confirmed_by")
    private Long confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.recordedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
