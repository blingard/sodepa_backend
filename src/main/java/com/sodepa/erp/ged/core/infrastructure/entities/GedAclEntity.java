package com.sodepa.erp.ged.core.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * Règle de contrôle d'accès granulaire (ALLOW / DENY) sur un dossier ou un document GED.
 */
@Entity
@Table(name = "ged_acl", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_acl_regle", columnNames = {"cible_type", "cible_id", "principal_type", "principal_id", "droit"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedAclEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "cible_type", nullable = false, length = 20)
    private GedAclTargetType cibleType;

    @Column(name = "cible_id", nullable = false)
    private UUID cibleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "principal_type", nullable = false, length = 20)
    private GedPrincipalType principalType;

    @Column(name = "principal_id", nullable = false, length = 120)
    private String principalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "droit", nullable = false, length = 30)
    private GedAclRight droit;

    @Column(name = "deny", nullable = false)
    @Builder.Default
    private boolean deny = false;

    @Column(name = "expire_le")
    private Instant expireLe;

    @Column(name = "accorde_par", nullable = false, length = 64)
    private String accordePar;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;
}
