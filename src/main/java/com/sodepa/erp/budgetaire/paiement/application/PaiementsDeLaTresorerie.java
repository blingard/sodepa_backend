package com.sodepa.erp.budgetaire.paiement.application;

import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;

import java.util.UUID;

/**
 * Port de la Trésorerie (US-BUD-243) : elle signale chaque paiement fait sur un
 * bon d'engagement.
 *
 * <p>
 * L'opération a sa propre transaction et un refus est un résultat : le budget
 * n'annule jamais un paiement déjà fait, il le signale à son chef de service.
 * Aucune habilitation budgétaire n'est exigée, la Trésorerie a contrôlé la
 * sienne. Les encaissements passent par {@code ExecutionBudgetaire.imputerRecette}.
 * </p>
 */
public interface PaiementsDeLaTresorerie {

    ResultatPaiement signaler(ConstaterPaiementInput paiement);

    /**
     * Un paiement est constaté sur le bon d'un dossier d'un autre module.
     *
     * @param solde plus rien à liquider ni à payer sur les bons de ce dossier
     */
    record PaiementConstate(String module, UUID dossierId, UUID engagementId, long montant, boolean solde) {
    }
}
