package com.sodepa.erp.budgetaire.programmation.infrastructure.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/** Montant d'une activité pour une année. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class MontantCdmt {

    @Column(name = "activite_id", nullable = false)
    private UUID activiteId;

    @Column(name = "annee", nullable = false)
    private int annee;

    @Column(name = "montant", nullable = false)
    private long montant;
}
