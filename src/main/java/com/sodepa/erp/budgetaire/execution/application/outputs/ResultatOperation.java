package com.sodepa.erp.budgetaire.execution.application.outputs;

import com.sodepa.erp.share.erreurs.ConflitMetierException;

import java.util.List;
import java.util.UUID;

/**
 * Réponse du budget à une opération : acceptée, rejouée ou refusée.
 *
 * <p>
 * Un refus est un résultat, pas une exception : le module appelant décide de
 * ce qu'il en fait (afficher le motif, garder sa pièce en brouillon), sans que
 * sa transaction soit annulée (US-BUD-240). Celui qui veut échouer appelle
 * {@link #exigerAcceptee()}, qui lève un 409 portant le disponible restant.
 * </p>
 *
 * @param operationId opération enregistrée ; nul si refusée
 * @param lignes      disponible de chaque ligne touchée, après l'opération
 * @param refus       motif ; nul si acceptée
 */
public record ResultatOperation(Statut statut, UUID operationId, List<LigneApresOperation> lignes,
                                RefusOperation refus) {

    public enum Statut {
        /** Enregistrée par cet appel. */
        ACCEPTEE,
        /** Déjà enregistrée sous la même clé : rien n'a été écrit, le résultat initial est rendu. */
        REJOUEE,
        /** Rien n'a été écrit. */
        REFUSEE
    }

    public static ResultatOperation acceptee(UUID operationId, List<LigneApresOperation> lignes) {
        return new ResultatOperation(Statut.ACCEPTEE, operationId, List.copyOf(lignes), null);
    }

    public static ResultatOperation rejouee(UUID operationId, List<LigneApresOperation> lignes) {
        return new ResultatOperation(Statut.REJOUEE, operationId, List.copyOf(lignes), null);
    }

    public static ResultatOperation refusee(RefusOperation refus) {
        return new ResultatOperation(Statut.REFUSEE, null, List.of(), refus);
    }

    /** Acceptée maintenant ou lors d'un appel précédent. */
    public boolean acceptee() {
        return statut != Statut.REFUSEE;
    }

    /**
     * @return ce résultat, s'il n'est pas un refus
     * @throws ConflitMetierException 409, avec le code du refus et, sous {@code details},
     *                                la ligne, son disponible et le montant demandé
     */
    public ResultatOperation exigerAcceptee() {
        if (!acceptee()) {
            throw new ConflitMetierException(refus.code(), refus.message(), refus.details());
        }
        return this;
    }
}
