package com.sodepa.erp.budgetaire.programmation.infrastructure.entities;

import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Rapport d'évaluation de l'exécution qui précède la campagne (US-BUD-504). */
@Entity
@Table(name = "budget_evaluation")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class EvaluationEntity {

    @Id
    private UUID id;

    /** Exercice préparé ; le rapport porte sur le précédent. */
    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatDossier etat;

    @Column(name = "synthese", length = 8000)
    private String synthese;

    /** Chiffres figés au dépôt, en JSON ; nul avant. */
    @Column(name = "contenu", columnDefinition = "text")
    private String contenu;

    @Column(name = "genere_par", nullable = false, length = 100, updatable = false)
    private String genereePar;

    @Column(name = "genere_le", nullable = false, updatable = false)
    private Instant genereeLe;

    @Column(name = "depose_par", length = 100)
    private String deposeePar;

    @Column(name = "depose_le")
    private Instant deposeeLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ElementCollection
    @CollectionTable(name = "budget_evaluation_analyse", joinColumns = @JoinColumn(name = "evaluation_id"))
    @Builder.Default
    private List<AnalyseProgramme> analyses = new ArrayList<>();
}
