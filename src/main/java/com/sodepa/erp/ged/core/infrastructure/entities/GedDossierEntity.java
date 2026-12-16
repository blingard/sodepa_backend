package com.sodepa.erp.ged.core.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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

import java.time.Instant;
import java.util.UUID;

/**
 * Nœud du plan de classement hiérarchique GED utilisant un chemin matérialisé.
 */
@Entity
@Table(name = "ged_dossier", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_dossier_tenant_code", columnNames = {"tenant_id", "code"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedDossierEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private GedDossierEntity parent;

    @Column(name = "code", nullable = false, length = 80)
    private String code;

    @Column(name = "nom", nullable = false, length = 200)
    private String nom;

    @Column(name = "materialized_path", nullable = false, length = 1000)
    private String materializedPath;

    @Column(name = "unite_proprietaire_code", length = 50)
    private String uniteProprietaireCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "confidentialite_defaut", nullable = false, length = 30)
    private ConfidentialityLevel confidentialiteDefaut;

    @Column(name = "herite_acl", nullable = false)
    @Builder.Default
    private boolean heriteAcl = true;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;
}
