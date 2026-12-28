package com.sodepa.erp.budgetaire.liquidation.infrastructure.entities;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** * Liquidation : l'ordonnateur constate ce que la SODEPA doit sur un bon
 * d'engagement (F-BUD-033). */
@Entity
@Table(name = "budget_liquidation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class LiquidationEntity {

    @Id
    private UUID id;

    /** Attribué quand la liquidation est prononcée. */
    @Column(name = "numero", length = 60)
    private String numero;

    @Column(name = "engagement_id", nullable = false, updatable = false)
    private UUID engagementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TypeLiquidation type;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatLiquidation etat;

    @Column(name = "reference_facture", nullable = false, length = 100)
    private String referenceFacture;

    @Column(name = "date_facture")
    private LocalDate dateFacture;

    @Column(name = "montant_facture", nullable = false)
    private Long montantFacture;

    /** Montant liquidé, dans la limite de l'engagé (RG-BUD-025). */
    @Column(name = "montant", nullable = false)
    private Long montant;

    /** Écart de la facture, jusqu'à la signature du complément (H-18). */
    @Column(name = "montant_en_attente", nullable = false)
    private Long montantEnAttente;

    @Column(name = "definitive", nullable = false)
    private boolean definitive;

    /** Bon établi pour couvrir l'écart. */
    @Column(name = "complement_id")
    private UUID complementId;

    @Column(name = "propose_par", length = 100, updatable = false)
    private String proposePar;

    @Column(name = "propose_le", updatable = false)
    private Instant proposeLe;

    @Column(name = "prononce_par", length = 100)
    private String prononcePar;

    @Column(name = "prononce_le")
    private Instant prononceLe;

    /** Lignes liquidées ; pour une dépense de caisse, celles qui la portent vraiment. Vide tant qu'elle n'est que proposée. */
    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "budget_liquidation_imputation", joinColumns = @JoinColumn(name = "liquidation_id"))
    @OrderColumn(name = "rang")
    private List<ImputationLigne> imputations = new ArrayList<>();

    /** Écriture comptable qui constate la dépense (US-BUD-243). */
    @Column(name = "ecriture_id")
    private UUID ecritureId;

    @Column(name = "ecriture_piece", length = 50)
    private String ecriturePiece;

    @Column(name = "rapprochee_le")
    private Instant rapprocheeLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
