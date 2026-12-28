package com.sodepa.erp.budgetaire.commun;

import java.util.Map;

/**
 * Prénom et nom des utilisateurs cités par des fiches, résolus en une seule
 * lecture ({@link CircuitReferentielBudgetaire#noms}).
 *
 * <p>
 * Les fiches gardent l'identifiant de qui les a demandées, validées ou
 * modifiées ; un UUID ne dit rien à l'utilisateur (#169). Un auteur introuvable
 * (compte supprimé, {@code SYSTEME}) reste sans nom, sans erreur.
 * </p>
 */
public record NomsActeurs(Map<String, String> parIdentifiant) {

    /** Aucun nom : aperçu d'une demande en attente, dont l'enveloppe porte déjà l'auteur. */
    public static final NomsActeurs AUCUN = new NomsActeurs(Map.of());

    /** « Prénom Nom », ou {@code null} si l'identifiant est absent ou inconnu. */
    public String de(String identifiant) {
        return identifiant == null ? null : parIdentifiant.get(identifiant);
    }
}
