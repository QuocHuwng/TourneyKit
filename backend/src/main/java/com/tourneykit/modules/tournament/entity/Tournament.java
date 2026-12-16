package com.tourneykit.modules.tournament.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tourneykit.modules.sport.entity.Sport;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "tournaments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Tournament {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 80)
    private String code;

    @Column(name = "invite_code", nullable = false, unique = true, length = 40)
    private String inviteCode;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 60)
    private String sport;

    @Column(name = "sport_id")
    private Long sportId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sport_id", insertable = false, updatable = false)
    private Sport sportRef;

    @Column(name = "allow_multi_event_registration", nullable = false)
    @Builder.Default
    private boolean allowMultiEventRegistration = false;

    @Column(name = "max_events_per_athlete", nullable = false)
    @Builder.Default
    private int maxEventsPerAthlete = 3;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "venue_address", length = 255)
    private String venueAddress;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String visibility = "PUBLIC";

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String format = "GROUP_KNOCKOUT";

    @Column(nullable = false, length = 30)
    @Builder.Default
    private String status = "REGISTRATION";

    @Column(name = "time_window_start", nullable = false)
    @Builder.Default
    private LocalTime timeWindowStart = LocalTime.of(8, 0);

    @Column(name = "time_window_end", nullable = false)
    @Builder.Default
    private LocalTime timeWindowEnd = LocalTime.of(18, 0);

    @Column(name = "match_duration_minutes", nullable = false)
    @Builder.Default
    private int matchDurationMinutes = 45;

    @Column(name = "min_rest_minutes", nullable = false)
    @Builder.Default
    private int minRestMinutes = 30;

    @Column(name = "max_matches_per_day", nullable = false)
    @Builder.Default
    private int maxMatchesPerDay = 3;

    @Column(name = "is_locked", nullable = false)
    @Builder.Default
    private boolean locked = false;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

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
