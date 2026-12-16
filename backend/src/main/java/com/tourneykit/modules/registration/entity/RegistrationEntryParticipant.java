package com.tourneykit.modules.registration.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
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
        name = "registration_entry_participants",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_rep_active_athlete_event",
                        columnNames = {"tournament_id", "event_id", "athlete_id", "active_guard"}
                ),
                @UniqueConstraint(
                        name = "uk_rep_entry_jersey",
                        columnNames = {"entry_id", "jersey_number"}
                )
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegistrationEntryParticipant {

    public static final byte ACTIVE_GUARD_VALUE = (byte) 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entry_id", insertable = false, updatable = false)
    private RegistrationEntry entry;

    @Column(name = "tournament_id", nullable = false)
    private Long tournamentId;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "athlete_id", nullable = false)
    private Long athleteId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "athlete_id", insertable = false, updatable = false)
    private TournamentAthlete athlete;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ParticipantRole role = ParticipantRole.PLAYER;

    @Column(name = "jersey_number")
    private Integer jerseyNumber;

    @Column(name = "participant_attributes_json", columnDefinition = "TEXT")
    private String participantAttributesJson;

    @Column(name = "athlete_snapshot_json", nullable = false, columnDefinition = "TEXT")
    private String athleteSnapshotJson;

    @Column(name = "snapshot_locked_at")
    private Instant snapshotLockedAt;

    @Column(name = "active_guard", columnDefinition = "TINYINT")
    @Builder.Default
    private Byte activeGuard = ACTIVE_GUARD_VALUE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }
}
