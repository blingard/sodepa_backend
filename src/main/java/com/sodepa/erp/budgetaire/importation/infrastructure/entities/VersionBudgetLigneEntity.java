package com.sodepa.erp.budgetaire.importation.infrastructure.entities;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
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
import lombok.Setter;

import java.util.UUID;

/** Ligne d'une version importée, telle que lue dans le fichier : ses codes se relisent même si un référentiel change. */
@Entity
@Table(name = "budget_version_ligne")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class VersionBudgetLigneEntity {

    @Id
    private UUID id;

    @Column(name = "version_id", nullable = false, updatable = false)
    private UUID versionId;

    /** Numéro de ligne dans l'onglet Budget. */
    @Column(name = "ligne_fichier", nullable = false, updatable = false)
    private Integer ligneFichier;

    @Column(name = "structure_code", nullable = false, length = 50, updatable = false)
    private String structureCode;

    @Column(name = "element_code", nullable = false, length = 30, updatable = false)
    private String elementCode;

    @Column(name = "nature_code", nullable = false, length = 30, updatable = false)
    private String natureCode;

    @Column(name = "source_code", length = 30, updatable = false)
    private String sourceCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "section", nullable = false, length = 20, updatable = false)
    private SectionBudgetaire section;

    @Enumerated(EnumType.STRING)
    @Column(name = "sens", nullable = false, length = 10, updatable = false)
    private SensBudgetaire sens;

    @Column(name = "credit", nullable = false, updatable = false)
    private Long credit;

    @Column(name = "commentaire", length = 1000, updatable = false)
    private String commentaire;
}
