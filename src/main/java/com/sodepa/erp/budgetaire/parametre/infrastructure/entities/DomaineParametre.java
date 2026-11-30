package com.sodepa.erp.budgetaire.parametre.infrastructure.entities;

/**
 * Module qui lit un paramètre. La table est unique (F-BUD-028) : le domaine
 * dit à qui s'adresse une valeur, il ne sépare pas les tables.
 */
public enum DomaineParametre {
    ACHATS,
    TRESORERIE,
    MISSIONS,
    BUDGET,
    ARCHIVES
}
