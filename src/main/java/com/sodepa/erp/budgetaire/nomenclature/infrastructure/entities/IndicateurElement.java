package com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * Indicateur d'un élément, tel qu'il est stocké (table
 * {@code budget_element_indicateur}, changelog 38.0).
 *
 * <p>
 * Une valeur de l'élément, sans identité propre : les indicateurs se
 * remplacent d'un bloc avec le libellé et le responsable, par une demande de
 * modification, et l'ordre de saisie est gardé.
 * </p>
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class IndicateurElement {

    @Column(nullable = false, length = 255)
    private String libelle;

    @Column(nullable = false, length = 30)
    private String unite;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal cible;
}
