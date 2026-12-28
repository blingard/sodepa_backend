package com.sodepa.erp.budgetaire.commun.perimetre;

import java.util.Set;
import java.util.UUID;

/**
 * Structures budgétaires qu'un utilisateur voit et traite (US-BUD-115).
 *
 * @param toutes     vrai pour la vue globale : {@code structures} ne compte plus
 * @param structures structures budgétaires du périmètre, vide si l'utilisateur n'en a aucune
 */
public record Perimetre(boolean toutes, Set<UUID> structures) {

    public static final Perimetre GLOBAL = new Perimetre(true, Set.of());

    /** Identifiant qu'aucune structure ne porte : une clause « in » vide n'est pas du SQL valable partout. */
    private static final Set<UUID> AUCUNE = Set.of(new UUID(0L, 0L));

    public boolean couvre(UUID structureId) {
        return toutes || structures.contains(structureId);
    }

    /** Les structures, pour une clause « in » : jamais vide. */
    public Set<UUID> pourRequete() {
        return structures.isEmpty() ? AUCUNE : structures;
    }
}
