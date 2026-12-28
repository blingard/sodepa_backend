package com.sodepa.erp.budgetaire.recette.infrastructure.entities;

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
 * Encaissement signalé au budget (US-BUD-401). Son montant ne change jamais ;
 * l'imputation, elle, se corrige par un mouvement inverse.
 */
@Entity
@Table(name = "budget_encaissement")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class EncaissementEntity {

    @Id
    private UUID id;

    /** Clé donnée par la Trésorerie : un encaissement renvoyé ne compte qu'une fois (RG-BUD-031). */
    @Column(name = "cle", nullable = false, length = 150, updatable = false)
    private String cle;

    @Column(name = "montant", nullable = false, updatable = false)
    private Long montant;

    @Column(name = "date_encaissement", nullable = false, updatable = false)
    private LocalDate dateEncaissement;

    @Enumerated(EnumType.STRING)
    @Column(name = "lieu", nullable = false, length = 20, updatable = false)
    private LieuEncaissement lieu;

    /** Numéro de la quittance ou du bordereau. */
    @Column(name = "reference", nullable = false, length = 100, updatable = false)
    private String reference;

    @Column(name = "payeur", length = 255, updatable = false)
    private String payeur;

    /** Structure reconnue, puis celle de la ligne imputée ; nulle si l'unité signalée est inconnue. */
    @Column(name = "structure_id")
    private UUID structureId;

    @Column(name = "nature_id")
    private UUID natureId;

    /** Unité et nature telles que la Trésorerie les a écrites. */
    @Column(name = "unite_indiquee", length = 255, updatable = false)
    private String uniteIndiquee;

    @Column(name = "nature_indiquee", length = 255, updatable = false)
    private String natureIndiquee;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatEncaissement etat;

    /** Pourquoi aucune ligne n'a été trouvée. */
    @Column(name = "motif_attente", length = 500)
    private String motifAttente;

    @Column(name = "ligne_id")
    private UUID ligneId;

    /** Nombre d'imputations déjà faites : il distingue les opérations successives au journal. */
    @Column(name = "imputations", nullable = false)
    private Integer imputations;

    @Column(name = "impute_par", length = 100)
    private String imputePar;

    @Column(name = "impute_le")
    private Instant imputeLe;

    @Column(name = "motif_annulation", length = 1000)
    private String motifAnnulation;

    @Column(name = "annule_par", length = 100)
    private String annulePar;

    @Column(name = "annule_le")
    private Instant annuleLe;

    @Column(name = "constate_par", nullable = false, length = 100, updatable = false)
    private String constatePar;

    @Column(name = "constate_le", nullable = false, updatable = false)
    private Instant constateLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    /** Clé, au journal, de l'imputation en cours. */
    public String cleImputation() {
        return "ENCAISSEMENT:" + id + ":" + imputations;
    }
}
