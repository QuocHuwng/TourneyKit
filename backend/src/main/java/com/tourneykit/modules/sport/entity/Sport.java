package com.tourneykit.modules.sport.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
        name = "sports",
        uniqueConstraints = @UniqueConstraint(name = "uk_sports_code", columnNames = "code")
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Sport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "supported_participation_types_json", nullable = false, length = 120)
    private String supportedParticipationTypesJson;

    @Column(name = "allow_multi_event_default", nullable = false)
    @Builder.Default
    private boolean allowMultiEventDefault = false;

    @Column(name = "uses_jersey_number", nullable = false)
    @Builder.Default
    private boolean usesJerseyNumber = false;

    @Column(name = "jersey_min")
    private Integer jerseyMin;

    @Column(name = "jersey_max")
    private Integer jerseyMax;

    @Column(name = "default_events_json", nullable = false, columnDefinition = "TEXT")
    private String defaultEventsJson;

    @Column(name = "rules_json", columnDefinition = "TEXT")
    private String rulesJson;

    @Column(nullable = false)
    @Builder.Default
    private boolean active = true;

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
