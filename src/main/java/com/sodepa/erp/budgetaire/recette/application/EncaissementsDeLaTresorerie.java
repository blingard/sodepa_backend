package com.sodepa.erp.budgetaire.recette.application;

import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;

/**
 * Port de la Trésorerie (US-BUD-401) : elle signale chaque encaissement, avec
 * l'unité et la nature telles qu'elle les connaît.
 *
 * <p>
 * L'opération a sa propre transaction et n'est jamais refusée faute de ligne :
 * l'encaissement attend alors dans la file « à imputer ». Aucune habilitation
 * budgétaire n'est exigée, la Trésorerie a contrôlé la sienne.
 * </p>
 */
public interface EncaissementsDeLaTresorerie {

    EncaissementOutput signaler(ConstaterEncaissementInput encaissement);
}
