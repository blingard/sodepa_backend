package com.sodepa.erp.ged.core.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.GedEliminationStatus;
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
 * Bordereau d'élimination SAE (NF Z42-013) soumis à séparation stricte Maker-Checker.
 */
@Entity
@Table(name = "ged_bordereau_elimination", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_elim_numero", columnNames = {"tenant_id", "numero_bordereau"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedBordereauEliminationEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "numero_bordereau", nullable = false, length = 80)
    private String numeroBordereau;

    @Column(name = "motif", nullable = false, length = 500)
    private String motif;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut", nullable = false, length = 30)
    private GedEliminationStatus statut;

    @Column(name = "maker_id", nullable = false, length = 64)
    private String makerId;

    @Column(name = "maker_nom", length = 200)
    private String makerNom;

    @Column(name = "checker_id", length = 64)
    private String checkerId;

    @Column(name = "checker_nom", length = 200)
    private String checkerNom;

    @Column(name = "motif_decision_checker", length = 500)
    private String motifDecisionChecker;

    @Column(name = "bordereau_pdf_sha256", length = 64)
    private String bordereauPdfSha256;

    @Column(name = "nb_documents", nullable = false)
    @Builder.Default
    private int nbDocuments = 0;

    @Column(name = "nb_versions_purgees", nullable = false)
    @Builder.Default
    private int nbVersionsPurgees = 0;

    @Column(name = "taille_totale_octets", nullable = false)
    @Builder.Default
    private long tailleTotaleOctets = 0L;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "decide_le")
    private Instant decideLe;
}
