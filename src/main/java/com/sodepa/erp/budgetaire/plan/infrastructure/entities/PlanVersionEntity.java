package com.sodepa.erp.budgetaire.plan.infrastructure.entities;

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

/**
 * Version signée du plan de codification (US-BUD-106, changelog 57.0).
 *
 * <p>
 * La version porte l'acte du DG (référence, date, PDF archivé dans la GED), sa
 * date d'effet, le classeur importé et les totaux du rapport. Son contenu,
 * l'instantané complet du plan, est dans {@link PlanVersionElementEntity} ; les
 * écarts lus par le validateur, dans {@link PlanVersionEcartEntity}.
 * </p>
 */
@Entity
@Table(name = "budget_plan_version")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class PlanVersionEntity {

    /** Fixé avant l'archivage des pièces, qui s'y rattachent dans la GED. */
    @Id
    private UUID id;

    /** Ordre d'import, attribué par la base ; nul sur une entité qui vient d'être enregistrée. */
    @Column(insertable = false, updatable = false)
    private Long numero;

    @Column(name = "reference_signature", nullable = false, length = 50, updatable = false)
    private String referenceSignature;

    @Column(name = "date_signature", nullable = false, updatable = false)
    private LocalDate dateSignature;

    @Column(name = "date_effet", nullable = false, updatable = false)
    private LocalDate dateEffet;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EtatPlanVersion etat;

    @Column(name = "document_signe_id", nullable = false, updatable = false)
    private UUID documentSigneId;

    @Column(name = "document_signe_fichier", length = 255, updatable = false)
    private String documentSigneFichier;

    @Column(name = "fichier_import_id", nullable = false, updatable = false)
    private UUID fichierImportId;

    @Column(name = "fichier_import_nom", length = 255, updatable = false)
    private String fichierImportNom;

    @Column(name = "demande_id")
    private UUID demandeId;

    @Column(name = "nb_crees", nullable = false)
    private int nbCrees;

    @Column(name = "nb_modifies", nullable = false)
    private int nbModifies;

    @Column(name = "nb_reactives", nullable = false)
    private int nbReactives;

    @Column(name = "nb_retires", nullable = false)
    private int nbRetires;

    @Column(name = "nb_inchanges", nullable = false)
    private int nbInchanges;

    @ElementCollection
    @CollectionTable(name = "budget_plan_version_avertissement", joinColumns = @JoinColumn(name = "version_id"))
    @OrderColumn(name = "ordre")
    @Builder.Default
    private List<AvertissementPlanVersion> avertissements = new ArrayList<>();

    @Column(name = "soumis_par", nullable = false, length = 100, updatable = false)
    private String soumisPar;

    @Column(name = "soumis_le", nullable = false, updatable = false)
    private Instant soumisLe;

    @Column(name = "valide_par", length = 100)
    private String validePar;

    @Column(name = "valide_le")
    private Instant valideLe;

    @Column(name = "motif_rejet", length = 1000)
    private String motifRejet;

    /** Verrou optimiste : deux décisions concurrentes sur la même version ne s'écrasent pas. */
    @Version
    @Column(nullable = false)
    private Long version;
}
