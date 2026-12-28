package com.sodepa.erp.budgetaire.indicateur.infrastructure.entities;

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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Valeur atteinte d'un indicateur à la fin d'un trimestre (US-BUD-406).
 *
 * <p>
 * L'indicateur n'a pas d'identité propre dans la nomenclature : il est désigné
 * par son élément et son libellé. Renommé, il redevient « non renseigné ».
 * </p>
 */
@Entity
@Table(name = "budget_indicateur_valeur")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ValeurIndicateurEntity {

    @Id
    private UUID id;

    @Column(name = "element_id", nullable = false, updatable = false)
    private UUID elementId;

    @Column(name = "indicateur", nullable = false, length = 255, updatable = false)
    private String indicateur;

    @Column(name = "exercice_id", nullable = false, updatable = false)
    private UUID exerciceId;

    @Column(name = "trimestre", nullable = false, updatable = false)
    private Integer trimestre;

    @Column(name = "valeur", nullable = false, precision = 18, scale = 4)
    private BigDecimal valeur;

    @Column(name = "commentaire", length = 1000)
    private String commentaire;

    @Column(name = "saisie_par", nullable = false, length = 100)
    private String saisiePar;

    @Column(name = "saisie_le", nullable = false)
    private Instant saisieLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
