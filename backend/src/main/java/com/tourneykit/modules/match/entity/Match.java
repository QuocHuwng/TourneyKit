package com.tourneykit.modules.match.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tourneykit.modules.draw.entity.Stage;
import com.tourneykit.modules.draw.entity.TournamentGroup;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.team.entity.Team;
import com.tourneykit.modules.tournament.entity.Venue;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "matches",
        uniqueConstraints = @UniqueConstraint(name = "uk_matches_tournament_code", columnNames = {"tournament_id", "match_code"})
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Match {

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

    @Column(name = "stage_id", nullable = false)
    private Long stageId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "stage_id", insertable = false, updatable = false)
    private Stage stage;

    @Column(name = "group_id")
    private Long groupId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id", insertable = false, updatable = false)
    private TournamentGroup group;

    @Column(name = "match_code", nullable = false, length = 30)
    private String matchCode;

    @Column(name = "round_number", nullable = false)
    @Builder.Default
    private int roundNumber = 1;

    @Column(name = "match_order", nullable = false)
    @Builder.Default
    private int matchOrder = 1;

    @Column(name = "team_a_id")
    private Long teamAId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_a_id", insertable = false, updatable = false)
    private Team teamA;

    @Column(name = "team_b_id")
    private Long teamBId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_b_id", insertable = false, updatable = false)
    private Team teamB;

    @Column(name = "venue_id")
    private Long venueId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id", insertable = false, updatable = false)
    private Venue venue;

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;

    @Column(name = "scheduled_start_time")
    private LocalTime scheduledStartTime;

    @Column(name = "scheduled_end_time")
    private LocalTime scheduledEndTime;

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String status = "UNSCHEDULED";

    @Column(name = "next_match_id")
    private Long nextMatchId;

    @Column(name = "next_match_slot", length = 10)
    private String nextMatchSlot;

    @Column(name = "is_bye", nullable = false)
    @Builder.Default
    private boolean bye = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
