package com.sodepa.erp.budgetaire.plan.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Champ modifié par un écart d'import, avec sa valeur avant et après, en texte. */
@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ChampEcart {

    @Column(nullable = false, length = 30)
    private String champ;

    @Column(columnDefinition = "text")
    private String avant;

    @Column(columnDefinition = "text")
    private String apres;
}
