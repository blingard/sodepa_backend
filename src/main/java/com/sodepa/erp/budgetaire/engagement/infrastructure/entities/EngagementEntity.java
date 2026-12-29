package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** * Bon d'engagement : l'acte qui engage la SODEPA et consomme le crédit
 * (F-BUD-010). Ses montants liquidé, payé et désengagé suivent le journal des
 * mouvements ; ils sont écrits dans la même transaction que lui. */
@Entity
@Table(name = "budget_engagement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class EngagementEntity {

    @Id
    private UUID id;

    @Column(name = "numero", nullable = false, length = 60, updatable = false)
    private String numero;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "structure_id", nullable = false, updatable = false)
    private UUID structureId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type_depense", nullable = false, length = 30, updatable = false)
    private TypeDepense typeDepense;

    /** Nulle pour une dépense qui ne suit pas les tranches d'achat. */
    @Enumerated(EnumType.STRING)
    @Column(name = "tranche", length = 30, updatable = false)
    private TrancheAchat tranche;

    @Enumerated(EnumType.STRING)
    @Column(name = "support", nullable = false, length = 30, updatable = false)
    private SupportCommande support;

    @Enumerated(EnumType.STRING)
    @Column(name = "circuit", nullable = false, length = 30, updatable = false)
    private CircuitSignature circuit;

    @Column(name = "objet", nullable = false, length = 500)
    private String objet;

    @Column(name = "beneficiaire", nullable = false, length = 255)
    private String beneficiaire;

    @Column(name = "fournisseur_id")
    private UUID fournisseurId;

    @Column(name = "reference_piece", nullable = false, length = 100)
    private String referencePiece;

    /** Engagé à l'établissement, toutes lignes confondues. */
    @Column(name = "montant", nullable = false, updatable = false)
    private Long montant;

    @Column(name = "montant_liquide", nullable = false)
    private Long montantLiquide;

    @Column(name = "montant_paye", nullable = false)
    private Long montantPaye;

    @Column(name = "montant_desengage", nullable = false)
    private Long montantDesengage;

    /** Montant total d'un marché, toutes années confondues (H-11). */
    @Column(name = "montant_contrat", updatable = false)
    private Long montantContrat;

    @Column(name = "visa_id", updatable = false)
    private UUID visaId;

    /** Bon que celui-ci complète (US-BUD-215). */
    @Column(name = "engagement_initial_id", updatable = false)
    private UUID engagementInitialId;

    @Column(name = "dossier_module", length = 30, updatable = false)
    private String dossierModule;

    @Column(name = "dossier_id", updatable = false)
    private UUID dossierId;

    /** Mois de la paie, « 2027-03 ». */
    @Column(name = "periode", length = 20, updatable = false)
    private String periode;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 30)
    private EtatEngagement etat;

    /** Signature attendue ; nulle hors du circuit. */
    @Enumerated(EnumType.STRING)
    @Column(name = "etape", length = 20)
    private EtapeSignature etape;

    /** Nombre de transmissions : un refus rouvre le circuit depuis le début. */
    @Column(name = "cycle", nullable = false)
    private Integer cycle;

    @Column(name = "motif_refus", length = 1000)
    private String motifRefus;

    @Column(name = "etabli_par", nullable = false, length = 100, updatable = false)
    private String etabliPar;

    @Column(name = "etabli_le", nullable = false, updatable = false)
    private Instant etabliLe;

    @Column(name = "signe_par", length = 100)
    private String signePar;

    @Column(name = "signe_le")
    private Instant signeLe;

    @Column(name = "annule_par", length = 100)
    private String annulePar;

    @Column(name = "annule_le")
    private Instant annuleLe;

    @Column(name = "motif_annulation", length = 1000)
    private String motifAnnulation;

    /** Dossier transmis au Service Financier à la signature. */
    @Column(name = "transmis_finances_le")
    private Instant transmisFinancesLe;

    /** Bon signé, édité et archivé. */
    @Column(name = "document_id")
    private UUID documentId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Builder.Default
    /** Lues par lots : un état de clôture parcourt des milliers de pièces. */
    @BatchSize(size = 200)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "budget_engagement_imputation", joinColumns = @JoinColumn(name = "engagement_id"))
    @OrderColumn(name = "rang")
    private List<ImputationLigne> imputations = new ArrayList<>();

    /** Clé de l'engagement au journal : la liquidation, le paiement et l'annulation la citent. */
    public String cle() {
        return "BE:" + id;
    }

    /** Encore engagé et pas liquidé. */
    public long resteALiquider() {
        return montant - montantDesengage - montantLiquide;
    }

    public long resteAPayer() {
        return montantLiquide - montantPaye;
    }

    /** État que ses montants donnent à un bon signé. */
    public void suivreSesMontants() {
        if (montantLiquide == 0) {
            return;
        }
        if (resteALiquider() > 0) {
            etat = EtatEngagement.LIQUIDE_PARTIELLEMENT;
        } else {
            etat = resteAPayer() == 0 ? EtatEngagement.PAYE : EtatEngagement.LIQUIDE;
        }
    }
}
