package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** Dépense attribuée par un autre module, dont le service du budget établit le bon (US-BUD-242). */
@Entity
@Table(name = "budget_engagement_proposition")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PropositionEngagementEntity {

    @Id
    private UUID id;

    @Column(name = "module", nullable = false, length = 30, updatable = false)
    private String module;

    @Column(name = "dossier_id", nullable = false, updatable = false)
    private UUID dossierId;

    @Column(name = "reference", nullable = false, length = 100)
    private String reference;

    @Column(name = "objet", nullable = false, length = 500)
    private String objet;

    @Column(name = "visa_id")
    private UUID visaId;

    @Column(name = "ligne_id", nullable = false)
    private UUID ligneId;

    @Column(name = "structure_id", nullable = false)
    private UUID structureId;

    @Column(name = "montant", nullable = false)
    private Long montant;

    @Column(name = "beneficiaire", nullable = false)
    private String beneficiaire;

    @Column(name = "fournisseur_id")
    private UUID fournisseurId;

    @Column(name = "propose_par", nullable = false, length = 100)
    private String proposePar;

    @Column(name = "propose_le", nullable = false)
    private Instant proposeLe;

    /** Bon établi ; annulé, la dépense est de nouveau à engager. */
    @Column(name = "engagement_id")
    private UUID engagementId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
