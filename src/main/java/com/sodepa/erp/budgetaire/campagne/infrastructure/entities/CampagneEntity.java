package com.sodepa.erp.budgetaire.campagne.infrastructure.entities;

import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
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

/** Campagne de préparation du budget d'un exercice, et sa lettre-circulaire (US-BUD-501). */
@Entity
@Table(name = "budget_campagne")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class CampagneEntity {

    @Id
    private UUID id;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "circulaire_reference", nullable = false, length = 100)
    private String circulaireReference;

    /** Départ du chronogramme. */
    @Column(name = "circulaire_recue_le", nullable = false)
    private LocalDate circulaireRecueLe;

    @Column(name = "orientations", length = 4000)
    private String orientations;

    @Column(name = "lettre", nullable = false, length = 8000)
    private String lettre;

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatActe etat;

    /** Effacé à la soumission suivante. */
    @Column(name = "motif_refus", length = 1000)
    private String motifRefus;

    @Column(name = "ouverte_par", nullable = false, length = 100, updatable = false)
    private String ouvertePar;

    @Column(name = "ouverte_le", nullable = false, updatable = false)
    private Instant ouverteLe;

    @Column(name = "soumise_par", length = 100)
    private String soumisePar;

    @Column(name = "soumise_le")
    private Instant soumiseLe;

    @Column(name = "signee_par", length = 100)
    private String signeePar;

    @Column(name = "signee_le")
    private Instant signeeLe;

    /** Lettre signée, archivée dans la GED. */
    @Column(name = "lettre_document_id")
    private UUID lettreDocumentId;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
