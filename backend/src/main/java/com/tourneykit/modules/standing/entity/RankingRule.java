package com.tourneykit.modules.standing.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "ranking_rules")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RankingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tournament_id", nullable = false, unique = true)
    private Long tournamentId;

    @Column(name = "points_win", nullable = false)
    @Builder.Default
    private int pointsWin = 3;

    @Column(name = "points_draw", nullable = false)
    @Builder.Default
    private int pointsDraw = 1;

    @Column(name = "points_loss", nullable = false)
    @Builder.Default
    private int pointsLoss = 0;

    @Column(name = "tie_breaker_order_json", nullable = false, length = 500)
    @Builder.Default
    private String tieBreakerOrderJson = "[\"POINTS\",\"GOAL_DIFF\",\"GOALS_FOR\",\"HEAD_TO_HEAD\"]";

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}
