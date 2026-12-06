package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Opération reçue d'un module, telle qu'elle a été acceptée (F-BUD-035).
 *
 * <p>
 * Elle porte la pièce d'origine et la clé d'idempotence de l'appelant : la même
 * clé rejouée rend le résultat initial au lieu d'un second effet (RG-BUD-031).
 * Une opération refusée n'est pas enregistrée : rejouée, elle est examinée de
 * nouveau, le disponible ayant pu changer entre-temps.
 * </p>
 *
 * <p>
 * Immuable, comme ses mouvements (RG-BUD-032) : l'entité n'a pas de setter, et
 * un déclencheur de la base refuse toute modification ou suppression.
 * </p>
 */
@Entity
@Immutable
@Table(name = "budget_operation")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OperationBudgetaireEntity {

    @Id
    private UUID id;

    /**
     * Numéro d'ordre dans le journal, attribué par la base à l'insertion
     * (changelog 49.0) : il ordonne l'historique, là où deux opérations peuvent
     * partager le même instant. Nul sur une entité qui vient d'être enregistrée.
     */
    @Column(insertable = false, updatable = false)
    private Long numero;

    @Column(name = "cle_idempotence", nullable = false, length = 150, updatable = false)
    private String cleIdempotence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private TypeOperation type;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "module_origine", nullable = false, length = 50, updatable = false)
    private String moduleOrigine;

    @Column(name = "type_piece", nullable = false, length = 50, updatable = false)
    private String typePiece;

    @Column(name = "reference_piece", nullable = false, length = 100, updatable = false)
    private String referencePiece;

    /** Visa consommé ou libéré, engagement réduit, opération corrigée. */
    @Column(name = "operation_origine_id", updatable = false)
    private UUID operationOrigineId;

    @Column(length = 500, updatable = false)
    private String motif;

    /** Date de l'acte (décision exécutoire, visa, signature du BE). */
    @Column(name = "date_operation", nullable = false, updatable = false)
    private LocalDate dateOperation;

    /** Résumé du contenu, pour refuser une clé réutilisée pour autre chose. */
    @Column(nullable = false, length = 64, updatable = false)
    private String empreinte;

    /** Utilisateur de la session qui a déclenché l'opération (CT-BUD-13). */
    @Column(nullable = false, length = 100, updatable = false)
    private String auteur;

    @Column(name = "enregistre_le", nullable = false, updatable = false)
    private Instant enregistreLe;
}
