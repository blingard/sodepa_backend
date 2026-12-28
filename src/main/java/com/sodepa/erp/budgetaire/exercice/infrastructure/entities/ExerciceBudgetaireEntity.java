package com.sodepa.erp.budgetaire.exercice.infrastructure.entities;

import com.sodepa.erp.workflow.application.creation.NonModifiableParCircuit;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Exercice budgétaire : l'année à laquelle se rattachent nomenclature, lignes
 * et budget (F-BUD-001).
 *
 * <p>
 * Distinct de l'exercice comptable ({@code compta_exercices}) : celui-ci suit
 * le cycle de la procédure budgétaire, l'autre découpe l'année en périodes.
 * Le schéma est porté par le changelog 32.0.
 * </p>
 *
 * <p>
 * Il n'existe qu'une fois validé par un second utilisateur : on garde donc
 * l'auteur de la demande et son validateur, que la table des demandes
 * maker-checker ne suffit pas à retrouver une fois purgée.
 * </p>
 */
@Entity
@Table(name = "budget_exercice")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ExerciceBudgetaireEntity {

    /** Identifiant, fixé dès la demande de création (voir {@code ExerciceBudgetaireAdapter}). */
    @Id
    private UUID id;

    /** Année civile de l'exercice, unique. */
    @Column(nullable = false, unique = true)
    private Integer annee;

    @NonModifiableParCircuit
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EtatExercice etat;

    /** Premier jour de l'exercice : le 1er janvier. */
    @NonModifiableParCircuit
    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;

    /** Dernier jour de l'exercice : le 31 décembre. */
    @NonModifiableParCircuit
    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;

    /** Demande maker-checker dont la validation a créé l'exercice. */
    @Column(name = "demande_creation_id")
    private UUID demandeCreationId;

    /** Utilisateur qui a demandé la création. */
    @Column(name = "cree_par", nullable = false, length = 100)
    private String creePar;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    /** Utilisateur qui a validé la création, différent du demandeur. */
    @Column(name = "valide_par", nullable = false, length = 100)
    private String validePar;

    @Column(name = "valide_le", nullable = false)
    private Instant valideLe;

    // ─── Approbation par le Conseil d'Administration (US-BUD-102, changelog 53.0) ───

    /** Numéro de la résolution du CA qui approuve le budget, par exemple « RES-CA-2026-12 ». */
    @Column(name = "resolution_ca_reference", length = 50)
    private String resolutionCaReference;

    /** Date de la résolution. */
    @Column(name = "resolution_ca_date")
    private LocalDate resolutionCaDate;

    /** Résolution signée, archivée dans la GED et liée à l'exercice. */
    @NonModifiableParCircuit
    @Column(name = "resolution_ca_document_id")
    private UUID resolutionCaDocumentId;

    /** Nom du fichier archivé : la fiche l'affiche sans relire la GED. */
    @Column(name = "resolution_ca_fichier", length = 255)
    private String resolutionCaFichier;

    /** Demande maker-checker dont la validation a approuvé le budget. */
    @Column(name = "demande_approbation_id")
    private UUID demandeApprobationId;

    /** Utilisateur qui a enregistré la résolution. */
    @Column(name = "approbation_soumise_par", length = 100)
    private String approbationSoumisePar;

    @Column(name = "approbation_soumise_le")
    private Instant approbationSoumiseLe;

    /** Utilisateur qui a validé l'enregistrement, différent de son auteur. */
    @Column(name = "approbation_validee_par", length = 100)
    private String approbationValideePar;

    @Column(name = "approbation_validee_le")
    private Instant approbationValideeLe;

    // ─── Décision exécutoire du Directeur Général (US-BUD-103, changelog 54.0) ───

    /** Numéro de la décision qui rend le budget exécutoire, par exemple « DG-2026-087 ». */
    @Column(name = "decision_executoire_reference", length = 50)
    private String decisionExecutoireReference;

    /** Date de la décision : les crédits s'ouvrent à cette date (RG-BUD-038). */
    @Column(name = "decision_executoire_date")
    private LocalDate decisionExecutoireDate;

    /** Décision signée, archivée dans la GED et liée à l'exercice. */
    @NonModifiableParCircuit
    @Column(name = "decision_executoire_document_id")
    private UUID decisionExecutoireDocumentId;

    /** Nom du fichier archivé. */
    @Column(name = "decision_executoire_fichier", length = 255)
    private String decisionExecutoireFichier;

    /**
     * Utilisateur qui a enregistré la décision : le DG lui-même, l'acte
     * n'ayant pas de second regard dans l'ERP (voir {@code DecisionExecutoireAdapter}).
     */
    @Column(name = "rendu_executoire_par", length = 100)
    private String renduExecutoirePar;

    @Column(name = "rendu_executoire_le")
    private Instant renduExecutoireLe;

    /** Opération du journal (US-BUD-113) qui a ouvert les crédits des lignes. */
    @NonModifiableParCircuit
    @Column(name = "operation_ouverture_id")
    private UUID operationOuvertureId;

    // ─── Clôture (US-BUD-407, changelog 89.0) ───────────────────────────────

    @Column(name = "cloture_demandee_par", length = 100)
    private String clotureDemandeePar;

    /** Nulle sans demande en cours : un refus l'efface. */
    @Column(name = "cloture_demandee_le")
    private Instant clotureDemandeeLe;

    @Column(name = "cloture_motif_refus", length = 1000)
    private String clotureMotifRefus;

    @Column(name = "clos_par", length = 100)
    private String closPar;

    @Column(name = "clos_le")
    private Instant closLe;

    /** Crédits de dépense que l'exercice n'a pas consommés, perdus pour le suivant (US-BUD-408). */
    @Column(name = "credits_annules")
    private Long creditsAnnules;

    /**
     * Verrou optimiste : deux transitions d'état concurrentes (approbation,
     * décision exécutoire) ne peuvent pas s'écraser.
     */
    @Version
    @Column(nullable = false)
    private Long version;
}
