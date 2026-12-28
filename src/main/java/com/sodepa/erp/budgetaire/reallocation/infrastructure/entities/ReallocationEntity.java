package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import com.sodepa.erp.budgetaire.reallocation.application.CritereClassement;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Demande de réallocation : déplacer un crédit d'une ligne vers une autre
 * (F-BUD-021 à F-BUD-024).
 *
 * <p>
 * La demande ne change rien aux lignes avant son exécution : le crédit reste à
 * la ligne source, qui peut l'engager entre-temps (US-BUD-307), et rien ne
 * s'appuie sur lui côté bénéficiaire. Le crédit déplacé est au journal des
 * mouvements ; la demande dit pourquoi, et qui en a décidé.
 * </p>
 */
@Entity
@Table(name = "budget_reallocation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ReallocationEntity {

    @Id
    private UUID id;

    @Column(name = "numero", nullable = false, length = 60, updatable = false)
    private String numero;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    /** Ligne qui cède le crédit. */
    @Column(name = "ligne_source_id", nullable = false, updatable = false)
    private UUID ligneSourceId;

    /** Ligne qui le reçoit. */
    @Column(name = "ligne_cible_id", nullable = false, updatable = false)
    private UUID ligneCibleId;

    @Column(name = "structure_source_id", nullable = false, updatable = false)
    private UUID structureSourceId;

    @Column(name = "structure_cible_id", nullable = false, updatable = false)
    private UUID structureCibleId;

    @Column(name = "montant", nullable = false, updatable = false)
    private Long montant;

    @Column(name = "objet", nullable = false, length = 500, updatable = false)
    private String objet;

    @Column(name = "justification", nullable = false, length = 4000, updatable = false)
    private String justification;

    @Enumerated(EnumType.STRING)
    @Column(name = "urgence", nullable = false, length = 30, updatable = false)
    private DegreUrgence urgence;

    @Column(name = "impact", nullable = false, length = 2000, updatable = false)
    private String impact;

    @Column(name = "risques", nullable = false, length = 2000, updatable = false)
    private String risques;

    @Column(name = "demandeur", nullable = false, length = 100, updatable = false)
    private String demandeur;

    @Column(name = "demande_le", nullable = false, updatable = false)
    private Instant demandeLe;

    // ─── Classement (US-BUD-303) ────────────────────────────────────────────

    @Enumerated(EnumType.STRING)
    @Column(name = "niveau", nullable = false, length = 20)
    private NiveauReallocation niveau;

    /** Part du crédit initial de la ligne source, cumul compris ; nulle si ce crédit est nul. */
    @Column(name = "taux", precision = 20, scale = 2)
    private BigDecimal taux;

    /** Ce que la ligne source cédait déjà, ou devait céder, à la demande. */
    @Column(name = "deja_realloue", nullable = false)
    private Long dejaRealloue;

    /** Seuil de réallocation simple en vigueur à la demande. */
    @Column(name = "seuil", nullable = false, precision = 5, scale = 2)
    private BigDecimal seuil;

    /** Critères remplis, séparés par une virgule. */
    @Column(name = "criteres", nullable = false, length = 200)
    private String criteres;

    // ─── Avancement ─────────────────────────────────────────────────────────

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 30)
    private EtatReallocation etat;

    /** Où reprend le circuit après un complément ou la réponse d'une tutelle. */
    @Enumerated(EnumType.STRING)
    @Column(name = "etat_reprise", length = 30)
    private EtatReallocation etatReprise;

    /** Augmente quand la DAF renvoie la demande à l'analyse : l'analyste peut alors la reprendre. */
    @Column(name = "cycle", nullable = false)
    private Integer cycle;

    @Column(name = "complement_question", length = 2000)
    private String complementQuestion;

    @Column(name = "note_synthese", length = 4000)
    private String noteSynthese;

    @Column(name = "analysee_par", length = 100)
    private String analyseePar;

    @Column(name = "analysee_le")
    private Instant analyseeLe;

    /** Dernier jour laissé au comité. */
    @Column(name = "echeance_avis")
    private LocalDate echeanceAvis;

    @Column(name = "relance_le")
    private Instant relanceLe;

    // ─── Décision (US-BUD-305, US-BUD-306) ──────────────────────────────────

    @Column(name = "decision_numero", length = 60)
    private String decisionNumero;

    @Column(name = "decidee_par", length = 100)
    private String decideePar;

    @Column(name = "decidee_le")
    private Instant decideeLe;

    @Column(name = "mesure_conservatoire", nullable = false)
    private boolean mesureConservatoire;

    @Column(name = "mesure_justification", length = 2000)
    private String mesureJustification;

    @Column(name = "resolution_reference", length = 50)
    private String resolutionReference;

    @Column(name = "resolution_date")
    private LocalDate resolutionDate;

    // ─── Exécution (US-BUD-307) ─────────────────────────────────────────────

    /** Opération du journal qui a déplacé le crédit. */
    @Column(name = "operation_id")
    private UUID operationId;

    @Column(name = "executee_par", length = 100)
    private String executeePar;

    @Column(name = "executee_le")
    private Instant executeeLe;

    /** Montants des deux lignes juste avant l'exécution, figés pour le tableau rectifié. */
    @Column(name = "source_credit_ouvert")
    private Long sourceCreditOuvert;

    @Column(name = "source_consomme")
    private Long sourceConsomme;

    @Column(name = "cible_credit_ouvert")
    private Long cibleCreditOuvert;

    /** Pourquoi la demande est revenue au budget, ou à l'analyse. */
    @Column(name = "motif_retour", length = 1000)
    private String motifRetour;

    @Column(name = "motif_cloture", length = 1000)
    private String motifCloture;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Réponses de l'analyse, point par point. */
    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "budget_reallocation_point", joinColumns = @JoinColumn(name = "reallocation_id"))
    @OrderColumn(name = "rang")
    private List<ReponseAnalyse> analyse = new ArrayList<>();

    /** Clé de son opération au journal : une réallocation ne s'exécute qu'une fois (RG-BUD-031). */
    public String cle() {
        return "REALLOCATION:" + id;
    }

    public List<CritereClassement> listeDesCriteres() {
        return criteres.isEmpty() ? List.of() : Arrays.stream(criteres.split(",")).map(CritereClassement::valueOf).toList();
    }

    public void setListeDesCriteres(Collection<CritereClassement> remplis) {
        criteres = remplis.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }
}
