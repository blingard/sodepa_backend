package com.sodepa.erp.budgetaire.visa.application;

import java.util.UUID;

/**
 * Port des modules qui font viser une pièce (US-BUD-241) : la demande
 * d'acquisition demande son visa au lieu de se déclarer « budget disponible ».
 *
 * <p>
 * Aucune habilitation budgétaire n'est exigée : le module a contrôlé la sienne.
 * Ces appels rejoignent sa transaction, la pièce et sa demande de visa
 * existant ensemble ou pas du tout.
 * </p>
 */
public interface VisasDesModules {

    /** Demande le visa d'une pièce ; rend la demande déjà en cours s'il y en a une. */
    UUID demanderPour(PieceAViser piece);

    /** La pièce est abandonnée ou rejetée : sa demande se retire, ou son crédit revient au disponible. */
    void abandonnerPiece(String module, UUID pieceId, String motif);

    /**
     * @param module    module de la pièce, {@code ACHATS}
     * @param pieceId   identifiant de la pièce dans ce module
     * @param reference son numéro, affiché au service du budget
     * @param demandeur compte de celui qui exprime le besoin, prévenu de la décision ; à défaut, l'utilisateur connecté
     */
    record PieceAViser(String module, UUID pieceId, String reference, String objet, UUID ligneId, long montant,
                       String demandeur) {
    }

    /**
     * Le service du budget s'est prononcé sur la pièce d'un module.
     *
     * @param accorde vrai si le crédit est mis de côté ; faux pour un refus ou une libération
     */
    record VisaPrononce(String module, UUID pieceId, UUID visaId, String numero, boolean accorde, String motif) {
    }
}
