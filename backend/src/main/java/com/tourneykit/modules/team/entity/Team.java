package com.tourneykit.modules.team.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tourneykit.modules.registration.entity.TournamentEvent;
import com.tourneykit.modules.sport.entity.ParticipationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "teams",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_teams_id_tournament", columnNames = {"id", "tournament_id"}),
                @UniqueConstraint(name = "uk_teams_id_tourney_event", columnNames = {"id", "tournament_id", "event_id"})
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Team {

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

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 20)
    @Builder.Default
    private ParticipationType entryType = ParticipationType.TEAM;

    @Column(name = "attributes_json", columnDefinition = "TEXT")
    private String attributesJson;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "captain_user_id")
    private Long captainUserId;

    @Column(name = "captain_name", nullable = false, length = 150)
    private String captainName;

    @Column(name = "captain_email", nullable = false, length = 190)
    private String captainEmail;

    @Column(name = "registration_status", nullable = false, length = 30)
    @Builder.Default
    private String registrationStatus = "PENDING";

    @Column(name = "seed_number")
    private Integer seedNumber;

    @Column(name = "group_id")
    private Long groupId;

    @Column(length = 500)
    private String notes;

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
