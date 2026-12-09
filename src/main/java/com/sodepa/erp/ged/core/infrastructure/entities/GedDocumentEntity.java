package com.sodepa.erp.ged.core.infrastructure.entities;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Enveloppe métier d'un document logique GED, indépendante de ses versions binaires physiques.
 */
@Entity
@Table(name = "ged_document", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ged_document_chrono", columnNames = {"tenant_id", "numero_chrono"}),
        @UniqueConstraint(name = "uk_ged_doc_public_slug", columnNames = {"public_slug"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GedDocumentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "numero_chrono", nullable = false, length = 120)
    private String numeroChrono;

    @Column(name = "public_slug", length = 160)
    private String publicSlug;

    @Column(name = "titre", nullable = false, length = 300)
    private String titre;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_document_id", nullable = false)
    private GedTypeDocumentEntity typeDocument;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dossier_id")
    private GedDossierEntity dossier;

    @Enumerated(EnumType.STRING)
    @Column(name = "statut_cycle_vie", nullable = false, length = 30)
    private DocumentLifecycleStatus statutCycleVie;

    @Enumerated(EnumType.STRING)
    @Column(name = "niveau_confidentialite", nullable = false, length = 30)
    private ConfidentialityLevel niveauConfidentialite;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadonnees", columnDefinition = "jsonb")
    private Map<String, Object> metadonnees;

    @Column(name = "version_courante_id")
    private UUID versionCouranteId;

    @Column(name = "workflow_instance_id")
    private UUID workflowInstanceId;

    @Column(name = "unite_emettrice_code", length = 50)
    private String uniteEmettriceCode;

    @Column(name = "auteur_id", nullable = false, length = 64)
    private String auteurId;

    @Column(name = "publie_externe_le")
    private Instant publieExterneLe;

    @Column(name = "date_fin_dua")
    private LocalDate dateFinDua;

    @Column(name = "legal_hold", nullable = false)
    @Builder.Default
    private boolean legalHold = false;

    @Column(name = "legal_hold_motif", length = 500)
    private String legalHoldMotif;

    @Column(name = "legal_hold_par", length = 64)
    private String legalHoldPar;

    @Column(name = "legal_hold_le")
    private Instant legalHoldLe;

    @Column(name = "detruit_le")
    private Instant detruitLe;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "modifie_le")
    private Instant modifieLe;
}
