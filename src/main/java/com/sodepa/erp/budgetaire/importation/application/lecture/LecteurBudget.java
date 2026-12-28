package com.sodepa.erp.budgetaire.importation.application.lecture;

import com.sodepa.erp.budgetaire.importation.application.controle.ErreurBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudgetBrute;

import java.util.List;

/**
 * Lit un fichier de budget, sans rien contrôler de son contenu. Si la SODEPA
 * impose son propre fichier, seul le lecteur change.
 */
public interface LecteurBudget {

    /** @param erreurs erreurs qui empêchent la lecture (onglet ou colonne absents, fichier illisible) */
    record Contenu(List<LigneBudgetBrute> lignes, List<ErreurBudget> erreurs) {
    }

    Contenu lire(byte[] fichier);
}
