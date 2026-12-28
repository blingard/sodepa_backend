package com.sodepa.erp.budgetaire.reallocation.infrastructure.entities;

import com.sodepa.erp.budgetaire.reallocation.application.SensAvis;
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
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Avis motivé du comité de réallocation, sur les cinq points de la procédure ([PB] III 3 c, étape 3). */
@Entity
@Table(name = "budget_reallocation_avis")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AvisComiteEntity {

    /** Celui de la demande : elle ne passe qu'une fois devant le comité. */
    @Id
    @Column(name = "reallocation_id")
    private UUID reallocationId;

    @Column(name = "seance_le", nullable = false, updatable = false)
    private LocalDate seanceLe;

    @Enumerated(EnumType.STRING)
    @Column(name = "sens", nullable = false, length = 20, updatable = false)
    private SensAvis sens;

    @Column(name = "opportunite", nullable = false, length = 1000, updatable = false)
    private String opportunite;

    @Column(name = "regularite", nullable = false, length = 1000, updatable = false)
    private String regularite;

    @Column(name = "soutenabilite", nullable = false, length = 1000, updatable = false)
    private String soutenabilite;

    @Column(name = "priorite", nullable = false, length = 1000, updatable = false)
    private String priorite;

    @Column(name = "financement", nullable = false, length = 1000, updatable = false)
    private String financement;

    @Column(name = "enregistre_par", nullable = false, length = 100, updatable = false)
    private String enregistrePar;

    @Column(name = "enregistre_le", nullable = false, updatable = false)
    private Instant enregistreLe;

    /** Membres présents, nommés comme au procès-verbal ; aucun quorum n'est contrôlé (H-26). */
    @Builder.Default
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "budget_reallocation_membre", joinColumns = @JoinColumn(name = "reallocation_id"))
    @OrderColumn(name = "rang")
    @Column(name = "membre", nullable = false, length = 200)
    private List<String> membres = new ArrayList<>();
}
