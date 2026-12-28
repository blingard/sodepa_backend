package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

/** Bon de commande généré à la signature du bon d'engagement (US-BUD-211). */
@Entity
@Table(name = "budget_bon_commande")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class BonCommandeEntity {

    @Id
    private UUID id;

    @Column(name = "numero", nullable = false, length = 60, updatable = false)
    private String numero;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatBonCommande etat;

    @Column(name = "signe_le", nullable = false, updatable = false)
    private LocalDate signeLe;

    /** Fin du délai d'exécution. */
    @Column(name = "echeance", nullable = false)
    private LocalDate echeance;

    @Column(name = "mise_en_demeure_le")
    private LocalDate miseEnDemeureLe;

    /** Passée cette date, le bon de commande s'annule (RG-BUD-036). */
    @Column(name = "echeance_demeure")
    private LocalDate echeanceDemeure;

    @Column(name = "annule_le")
    private LocalDate annuleLe;

    @Column(name = "annule_par", length = 100)
    private String annulePar;

    @Column(name = "motif", length = 1000)
    private String motif;

    @Column(name = "document_id")
    private UUID documentId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Délai d'exécution dépassé sans livraison : le fournisseur peut être mis en demeure. */
    public boolean enRetard(LocalDate aujourdhui) {
        return etat == EtatBonCommande.TRANSMIS && aujourdhui.isAfter(echeance);
    }

    /** Délai de mise en demeure dépassé : le bon peut être annulé (RG-BUD-036). */
    public boolean annulable(LocalDate aujourdhui) {
        return etat == EtatBonCommande.EN_DEMEURE && aujourdhui.isAfter(echeanceDemeure);
    }
}
