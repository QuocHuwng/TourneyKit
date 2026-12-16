package com.tourneykit.modules.registration.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.tourneykit.modules.sport.entity.UniqueScope;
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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "registration_unique_claims",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_ruc_active_claim",
                columnNames = {
                        "tournament_id", "unique_scope", "scope_ref_id",
                        "field_key", "normalized_value", "active_guard"
                }
        )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegistrationUniqueClaim {

    public static final byte ACTIVE_GUARD_VALUE = (byte) 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tournament_id", nullable = false)
    private Long tournamentId;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entry_id", insertable = false, updatable = false)
    private RegistrationEntry entry;

    @Enumerated(EnumType.STRING)
    @Column(name = "unique_scope", nullable = false, length = 20)
    private UniqueScope uniqueScope;

    @Column(name = "scope_ref_id", nullable = false)
    private Long scopeRefId;

    @Column(name = "field_key", nullable = false, length = 64)
    private String fieldKey;

    @Column(name = "normalized_value", nullable = false, length = 190)
    private String normalizedValue;

    @Column(name = "active_guard", columnDefinition = "TINYINT")
    @Builder.Default
    private Byte activeGuard = ACTIVE_GUARD_VALUE;
}
