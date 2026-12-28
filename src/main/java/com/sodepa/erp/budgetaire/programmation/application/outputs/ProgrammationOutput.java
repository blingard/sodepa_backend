package com.sodepa.erp.budgetaire.programmation.application.outputs;

import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;

import java.util.List;

/**
 * Avancement de la programmation, et CDMT consolidé (US-BUD-510).
 *
 * @param totaux    par année, des seuls CDMT validés
 * @param enAttente programmes dont le CDMT n'est pas validé : le consolidé ne les compte pas
 */
public record ProgrammationOutput(int annee, List<Integer> annees, List<ProgrammeSuivi> programmes, List<Long> totaux,
                                  int enAttente) {

    /**
     * @param mien        l'utilisateur est le chef de ce programme
     * @param cdmt        nul tant que rien n'est enregistré
     * @param performance nul tant que rien n'est enregistré
     * @param totaux      du CDMT, un par année
     */
    public record ProgrammeSuivi(ProgrammeOutput programme, boolean mien, EtatDossier cdmt, EtatDossier performance,
                                 List<Long> totaux) {
    }
}
