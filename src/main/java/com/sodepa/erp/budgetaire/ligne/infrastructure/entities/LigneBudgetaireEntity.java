package com.sodepa.erp.budgetaire.ligne.infrastructure.entities;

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

/**
 * Ligne budgétaire : le niveau auquel un crédit est voté, puis contrôlé
 * (F-BUD-026, US-BUD-109).
 *
 * <p>
 * Une ligne croise un exercice, une structure, un élément de la nomenclature
 * et une nature ; la combinaison est unique. Le compte SYSCOHADA n'est pas
 * stocké : il est celui de la nature, qui ne change jamais de compte. La
 * source de financement qualifie la ligne sans entrer dans sa clé.
 * </p>
 *
 * <p>
 * Les lignes se rattachent à l'exercice, pas encore à une version : les
 * versions arrivent avec l'approbation du CA (US-BUD-102) et l'import
 * (US-BUD-111). L'état de l'exercice dit si la ligne se modifie encore.
 * </p>
 *
 * <p>
 * Seul le crédit initial est stocké ici. Les autres montants (crédit ouvert,
 * mis de côté, engagé, liquidé, payé) sont les compteurs de
 * {@code budget_ligne_situation}, somme du journal des mouvements
 * (US-BUD-113) ; voir {@code ExecutionBudgetaire}.
 * </p>
 */
@Entity
@Table(name = "budget_ligne")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class LigneBudgetaireEntity {

    /** Identifiant, déduit de la combinaison (voir {@code LigneBudgetaireAdapter.identifiantPour}). */
    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "structure_id", nullable = false, updatable = false)
    private UUID structureId;

    /** Élément sans enfant actif au moment de la création. */
    @Column(name = "element_id", nullable = false, updatable = false)
    private UUID elementId;

    @Column(name = "nature_id", nullable = false, updatable = false)
    private UUID natureId;

    /** Obligatoire pour une nature de dépense, facultative pour une recette. */
    @Column(name = "source_id")
    private UUID sourceId;

    /** Crédit voté, en FCFA, sans décimale. */
    @Column(name = "credit_initial", nullable = false)
    private Long creditInitial;

    /** Demande maker-checker dont la validation a créé la ligne. */
    @Column(name = "demande_creation_id", updatable = false)
    private UUID demandeCreationId;

    /** Version importée qui a créé la ligne (US-BUD-111) ; nul si elle a été saisie. */
    @Column(name = "version_import_id", updatable = false)
    private UUID versionImportId;

    /** Projet de budget dont la validation a créé la ligne (US-BUD-512) ; nul sinon. */
    @Column(name = "projet_id", updatable = false)
    private UUID projetId;

    @Column(name = "cree_par", nullable = false, length = 100, updatable = false)
    private String creePar;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @Column(name = "valide_par", nullable = false, length = 100, updatable = false)
    private String validePar;

    @Column(name = "valide_le", nullable = false, updatable = false)
    private Instant valideLe;

    /** Auteur de la dernière modification validée. */
    @Column(name = "modifie_par", length = 100)
    private String modifiePar;

    @Column(name = "modifie_le")
    private Instant modifieLe;

    /** Verrou optimiste : deux validations concurrentes ne s'écrasent pas. */
    @Version
    @Column(nullable = false)
    private Long version;
}
