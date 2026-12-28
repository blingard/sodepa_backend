package com.sodepa.erp.budgetaire.engagement.application;

import java.util.UUID;

/**
 * Port des modules dont une dépense est attribuée (US-BUD-242) : le service du
 * budget trouve le bon d'engagement à établir, déjà rempli.
 *
 * <p>
 * Le module a contrôlé ses habilitations ; l'appel rejoint sa transaction.
 * </p>
 */
public interface EngagementsDesModules {

    /** Propose le bon d'engagement ; une dépense déjà proposée est mise à jour tant qu'elle n'est pas engagée. */
    void proposer(DepenseAttribuee depense);

    /**
     * @param dossierId identifiant du dossier dans son module
     * @param reference numéro du dossier
     * @param visaId    visa de la demande ; nul pour une lettre commande ou un marché sans demande
     */
    record DepenseAttribuee(String module, UUID dossierId, String reference, String objet, UUID visaId, UUID ligneId,
                            long montant, String beneficiaire, UUID fournisseurId) {
    }

    /** Le bon d'un dossier est annulé : la dépense est de nouveau à engager. */
    record EngagementAnnule(String module, UUID dossierId, UUID engagementId, String numero) {
    }
}
