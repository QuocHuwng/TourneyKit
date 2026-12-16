package com.tourneykit.modules.draw.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "draw_history")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DrawHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tournament_id", nullable = false)
    private Long tournamentId;

    @Column(name = "event_id")
    private Long eventId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", insertable = false, updatable = false)
    private TournamentEvent event;

    @Column(name = "draw_type", nullable = false, length = 30)
    @Builder.Default
    private String drawType = "INITIAL_DRAW";

    @Column(name = "random_seed", nullable = false, length = 100)
    private String randomSeed;

    @Column(name = "input_snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String inputSnapshotJson;

    @Column(name = "result_snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String resultSnapshotJson;

    @Column(name = "drawn_by")
    private Long drawnBy;

    @Column(name = "drawn_at", nullable = false, updatable = false)
    private Instant drawnAt;

    @Column(length = 300)
    private String note;

    @PrePersist
    void onCreate() {
        this.drawnAt = Instant.now();
    }
}
