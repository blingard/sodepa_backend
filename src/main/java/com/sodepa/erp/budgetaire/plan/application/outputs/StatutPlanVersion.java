package com.sodepa.erp.budgetaire.plan.application.outputs;

import com.sodepa.erp.budgetaire.plan.infrastructure.entities.EtatPlanVersion;

import java.time.LocalDate;

/**
 * Statut d'une version tel que l'écran l'affiche, déduit de son état et des
 * dates d'effet : une version validée est programmée, en vigueur ou remplacée
 * selon le jour.
 */
public enum StatutPlanVersion {

    SOUMISE,
    REJETEE,
    /** Validée, date d'effet à venir. */
    PROGRAMMEE,
    /** La plus récente des versions validées dont la date d'effet est passée. */
    EN_VIGUEUR,
    /** Remplacée par une version plus récente, avant ou après sa date d'effet. */
    REMPLACEE;

    /**
     * @param enVigueur vrai si c'est la version validée la plus récente déjà entrée en vigueur
     */
    public static StatutPlanVersion de(EtatPlanVersion etat, LocalDate dateEffet, LocalDate aujourdhui,
                                       boolean enVigueur) {
        return switch (etat) {
            case SOUMISE -> SOUMISE;
            case REJETEE -> REJETEE;
            case REMPLACEE -> REMPLACEE;
            case VALIDEE -> dateEffet.isAfter(aujourdhui) ? PROGRAMMEE : enVigueur ? EN_VIGUEUR : REMPLACEE;
        };
    }
}
