package com.sodepa.erp.budgetaire.visa.infrastructure.entities;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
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

/** * Demande de visa et mise de côté du crédit (US-BUD-201). Les montants mis de
 * côté sont au journal des mouvements ; la demande dit pour quoi, pour qui et ce
 * qu'elle est devenue. */
@Entity
@Table(name = "budget_visa")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class VisaBudgetaireEntity {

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

    /** {@code BUDGET} pour une demande saisie dans le budget, {@code ACHATS} pour une demande d'acquisition. */
    @Column(name = "module_origine", nullable = false, length = 30, updatable = false)
    private String moduleOrigine;

    /** Numéro de la demande, des TDR ou de la fiche d'entretien. */
    @Column(name = "reference_piece", nullable = false, length = 100)
    private String referencePiece;

    /** Identifiant de la pièce dans son module. */
    @Column(name = "piece_id", updatable = false)
    private UUID pieceId;

    @Column(name = "objet", nullable = false, length = 500)
    private String objet;

    @Column(name = "montant", nullable = false, updatable = false)
    private Long montant;

    @Enumerated(EnumType.STRING)
    @Column(name = "usage_vehicule", length = 20)
    private UsageVehicule usageVehicule;

    @Column(name = "document_id")
    private UUID documentId;

    @Column(name = "document_nom", length = 255)
    private String documentNom;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatVisa etat;

    @Column(name = "demandeur", nullable = false, length = 100, updatable = false)
    private String demandeur;

    @Column(name = "demande_le", nullable = false, updatable = false)
    private Instant demandeLe;

    @Column(name = "vise_par", length = 100)
    private String visePar;

    @Column(name = "vise_le")
    private Instant viseLe;

    /** Autorisation du DG, pour une réparation ou une étude. */
    @Column(name = "autorise_par", length = 100)
    private String autorisePar;

    @Column(name = "autorise_le")
    private Instant autoriseLe;

    /** Auteur du refus, de la libération ou de l'abandon. */
    @Column(name = "cloture_par", length = 100)
    private String cloturePar;

    @Column(name = "cloture_le")
    private Instant clotureLe;

    @Column(name = "motif", length = 1000)
    private String motif;

    /** Bon d'engagement qui a consommé le visa. */
    @Column(name = "engagement_id")
    private UUID engagementId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Builder.Default
    /** Lues par lots : un état de clôture parcourt des milliers de pièces. */
    @BatchSize(size = 200)
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "budget_visa_imputation", joinColumns = @JoinColumn(name = "visa_id"))
    @OrderColumn(name = "rang")
    private List<ImputationLigne> imputations = new ArrayList<>();

    /** Clé de la mise de côté au journal : le bon d'engagement la cite pour la consommer. */
    public String cle() {
        return "VISA:" + id;
    }
}
