package com.sodepa.erp.budgetaire.plan.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Avertissement du rapport d'import, conservé avec la version : le validateur
 * doit voir ce que l'auteur a accepté de soumettre malgré lui.
 */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class AvertissementPlanVersion {

    @Column(length = 30)
    private String onglet;

    private Integer ligne;

    @Column(nullable = false, length = 50)
    private String code;

    @Column(nullable = false, length = 1000)
    private String message;
}
