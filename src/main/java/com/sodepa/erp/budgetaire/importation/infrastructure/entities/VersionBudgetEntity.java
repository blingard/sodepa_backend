package com.sodepa.erp.budgetaire.importation.infrastructure.entities;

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
import java.util.UUID;

/** Version importée du budget d'un exercice (US-BUD-111). */
@Entity
@Table(name = "budget_version")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class VersionBudgetEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    /** Rang de la version dans l'exercice. */
    @Column(name = "numero", nullable = false, updatable = false)
    private Integer numero;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatVersionBudget etat;

    /** Classeur importé, dans la GED. */
    @Column(name = "fichier_id", nullable = false, updatable = false)
    private UUID fichierId;

    @Column(name = "fichier_nom", nullable = false, updatable = false)
    private String fichierNom;

    @Column(name = "commentaire", length = 1000, updatable = false)
    private String commentaire;

    @Column(name = "nb_lignes", nullable = false, updatable = false)
    private Integer nbLignes;

    @Column(name = "total_fonctionnement", nullable = false, updatable = false)
    private Long totalFonctionnement;

    @Column(name = "total_investissement", nullable = false, updatable = false)
    private Long totalInvestissement;

    @Column(name = "total_recettes", nullable = false, updatable = false)
    private Long totalRecettes;

    @Column(name = "demande_id")
    private UUID demandeId;

    @Column(name = "soumis_par", nullable = false, length = 100, updatable = false)
    private String soumisPar;

    @Column(name = "soumis_le", nullable = false, updatable = false)
    private Instant soumisLe;

    /** Celui qui a validé ou rejeté. */
    @Column(name = "valide_par", length = 100)
    private String validePar;

    @Column(name = "valide_le")
    private Instant valideLe;

    @Column(name = "motif_rejet", length = 1000)
    private String motifRejet;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
